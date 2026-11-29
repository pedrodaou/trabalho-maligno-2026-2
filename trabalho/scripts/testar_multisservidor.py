#!/usr/bin/env python3
"""E2E multisservidor: JVMs independentes, capacidades diferentes e falhas reais."""
import ast
import contextlib
import random
import queue
import re
import socket
import subprocess
import threading

import testar_distribuido as base


def resultado(saida):
    vetores = re.findall(r"\[(?:-?\d+(?:, )?)+\]", saida)
    assert vetores, saida
    return ast.literal_eval(vetores[-1])


def entrada_manual(vetor, exibicao="1\n"):
    return f"{len(vetor)}\n1\n" + "\n".join(map(str, vetor)) + "\n" + exibicao


def partes(saida):
    return [(int(porta), int(capacidade), int(tamanho)) for porta, capacidade, tamanho
            in re.findall(r"Servidor .*:(\d+): capacidade=(\d+), elementos=(\d+)", saida)]


def main():
    with contextlib.ExitStack() as pilha:
        servidores = [pilha.enter_context(base.servidor([f"-XX:ActiveProcessorCount={cpus}"]))
                      for cpus in (2, 3, 5, 2, 3)]
        portas = [porta for _, porta in servidores]
        todos = [item for porta in portas for item in ("127.0.0.1", porta)]
        rng = random.Random(29)
        for quantidade in (2, 3, 5):
            args = todos[:quantidade * 2]
            vetor = [rng.randrange(-128, 128) for _ in range(70)]
            saida = base.executar("ProgramaCliente", args, entrada_manual(vetor))
            base.conferir(resultado(saida) == sorted(vetor),
                          f"ordenacao e merges completos com {quantidade} servidores")
            distribuicao = partes(saida)
            base.conferir(len(distribuicao) == quantidade
                          and sum(tamanho for _, _, tamanho in distribuicao) == 70,
                          f"distribuicao cobre todos os elementos em {quantidade} servidores")
            capacidades = {porta: capacidade for porta, capacidade, _ in distribuicao}
            base.conferir(all(capacidades[porta] == capacidade for porta, capacidade
                              in zip(portas[:quantidade], (1, 2, 4, 1, 2))),
                          f"capacidade consultada em cada JVM ({quantidade} servidores)")
            if quantidade == 3:
                base.conferir({capacidade: tamanho for _, capacidade, tamanho in distribuicao}
                              == {1: 10, 2: 20, 4: 40}, "proporcao exata 1:2:4")

        for nome, vetor in [("unitario", [-128]), ("menor que quantidade de servidores", [127, -128]),
                            ("todos iguais", [7] * 17),
                            ("limites e repetidos", [127, -128, 0, -1, 127, -128, -1])]:
            saida = base.executar("ProgramaCliente", todos, entrada_manual(vetor))
            base.conferir(resultado(saida) == sorted(vetor), nome)
            if len(vetor) == 1:
                base.conferir(sum(tamanho == 0 for _, _, tamanho in partes(saida)) == 4,
                              "partes vazias com mais servidores que elementos")

        vetor = [rng.randrange(-128, 128) for _ in range(10003)]
        saida = base.executar("ProgramaCliente", todos, entrada_manual(vetor))
        base.conferir(resultado(saida) == sorted(vetor), "10.003 elementos contra referencia Python")
        saida = base.executar("ProgramaCliente", todos, "1000000\n2\n1\n")
        vetor = resultado(saida)
        base.conferir(len(vetor) == 1000000 and vetor == sorted(vetor)
                      and vetor[0] == -128 and vetor[-1] == 127,
                      "um milhao de elementos aleatorios em cinco servidores")
        saida = base.executar("ProgramaCliente", [x for porta in reversed(portas) for x in ("127.0.0.1", porta)],
                             entrada_manual([3, 1, 2], "2\n0\n1\n"))
        base.conferir(resultado(saida) == [1, 2], "enderecos em ordem inversa e exibicao de intervalo")

        processos = []
        try:
            for args in (todos, [x for porta in reversed(portas) for x in ("127.0.0.1", porta)]):
                processo = subprocess.Popen(base.comando("ProgramaCliente", args), cwd=base.ROOT,
                                            stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                            stderr=subprocess.PIPE, text=True)
                processo.stdin.write(entrada_manual([9, 3, -1, 2]))
                processo.stdin.close()
                processo.stdin = None
                processos.append(processo)
            for processo in processos:
                saida, erro = processo.communicate(timeout=30)
                base.conferir(processo.returncode == 0 and resultado(saida) == [-1, 2, 3, 9],
                              "clientes concorrentes em ordens opostas terminam sem impasse")
        finally:
            for processo in processos:
                if processo.poll() is None:
                    processo.kill()
                processo.wait(timeout=10)

        for args, trecho in [
            (todos + ["127.0.0.1"], "Uso:"),
            (todos + ["127.0.0.1", "abc"], "Falha no cliente"),
            (["127.0.0.1", portas[0], "127.0.0.1", portas[0]], "Servidor duplicado"),
            (["127.0.0.1", portas[0], "127.000.000.001", portas[0]], "Servidor duplicado"),
        ]:
            saida = base.executar("ProgramaCliente", args, entrada_manual([2, 1]), codigo=1)
            base.conferir(trecho in saida, "rejeicao de argumentos ou destinos duplicados")

        servidores[-1][0].parar()
        saida = base.executar("ProgramaCliente", todos, entrada_manual([2, 1]), codigo=1)
        base.conferir("Falha no cliente" in saida and "Ordenacao remota concluida" not in saida,
                      "servidor indisponivel impede resultado parcial")
        saida = base.executar("ProgramaCliente", todos[:-2], entrada_manual([3, -1, 2]))
        base.conferir(resultado(saida) == [-1, 2, 3], "conexoes liberadas apos falha parcial de conexao")

    with base.servidor(["-XX:ActiveProcessorCount=2"]) as (primeiro, porta_a), \
            base.servidor(["-XX:ActiveProcessorCount=2"]) as (_, porta_b):
        cliente = subprocess.Popen(base.comando("ProgramaCliente", ["127.0.0.1", porta_a,
                                                                   "127.0.0.1", porta_b]),
                                   cwd=base.ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   stderr=subprocess.STDOUT, text=True)
        linhas = queue.Queue()
        historico = []
        def ler_cliente():
            for linha in cliente.stdout:
                historico.append(linha)
                linhas.put(linha)
        leitora = threading.Thread(target=ler_cliente, daemon=True)
        leitora.start()
        try:
            cliente.stdin.write("8000000\n2\n3\n")
            cliente.stdin.close()
            for _ in range(2):
                while "capacidade=" not in linhas.get(timeout=30):
                    pass
            assert cliente.poll() is None, "Cliente terminou antes da desativacao concorrente."
            primeiro.parar()
            cliente.wait(timeout=30)
            leitora.join(timeout=5)
            saida = "".join(historico)
            base.conferir(cliente.returncode == 1 and "Falha no cliente" in saida
                          and "Ordenacao remota concluida" not in saida,
                          "DESATIVAR durante operacao distribuida retorna falha sem resultado parcial")
        finally:
            if cliente.poll() is None:
                cliente.kill()
            cliente.wait(timeout=10)
            cliente.stdout.close()
        saida = base.executar("ProgramaCliente", ["127.0.0.1", porta_b], entrada_manual([2, 1]))
        base.conferir(resultado(saida) == [1, 2], "outro servidor atende apos cancelamento distribuido")

    # Servidor TCP que aceita o cabecalho e cai durante a consulta de capacidade.
    with socket.socket() as escuta:
        escuta.bind(("127.0.0.1", 0))
        escuta.listen()
        def cair():
            with escuta.accept()[0] as conexao:
                conexao.settimeout(5)
                conexao.sendall(b"\xac\xed\x00\x05")
                conexao.recv(4096)
        thread = threading.Thread(target=cair)
        thread.start()
        saida = base.executar("ProgramaCliente", ["127.0.0.1", escuta.getsockname()[1]],
                             entrada_manual([2, 1]), codigo=1)
        thread.join(timeout=10)
        base.conferir(not thread.is_alive() and "Falha no cliente" in saida,
                      "queda durante consulta de capacidade retorna falha")

    print(f"{base.TOTAL} verificacoes E2E multisservidor aprovadas.")


if __name__ == "__main__":
    main()
