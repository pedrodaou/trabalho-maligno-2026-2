#!/usr/bin/env python3
"""E2E da primeira entrega: JVMs separadas, TCP real e verificacao das saidas."""
import ast
import contextlib
import queue
import re
import shutil
import socket
import subprocess
import threading
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOCKER = shutil.which("java") is None
TOTAL = 0


def comando(classe, argumentos=(), opcoes=(), nome=None):
    java = ["java", *opcoes, "-cp", "target/classes", "br.edu.grupo10.app." + classe,
            *map(str, argumentos)]
    if not DOCKER:
        return java
    docker = ["docker", "run", "--rm", "-i", "--network", "host"]
    if nome:
        docker += ["--name", nome]
    return docker + ["-v", f"{ROOT}:/app:ro", "-w", "/app", "eclipse-temurin:21-jdk", *java]


def executar(classe, argumentos=(), entrada="", opcoes=(), codigo=0, prazo=60):
    resultado = subprocess.run(comando(classe, argumentos, opcoes), input=entrada,
                               text=True, cwd=ROOT, capture_output=True, timeout=prazo)
    assert resultado.returncode == codigo, (resultado.returncode, resultado.stdout, resultado.stderr)
    return resultado.stdout + resultado.stderr


def conferir(condicao, descricao):
    global TOTAL
    assert condicao, descricao
    TOTAL += 1
    print(f"OK {TOTAL:02d}: {descricao}", flush=True)


class ServidorProcesso:
    def __init__(self, opcoes=()):
        self.nome = "ppd-e2e-" + uuid.uuid4().hex[:12]
        self.processo = subprocess.Popen(comando("ProgramaServidor", [0], opcoes=opcoes, nome=self.nome),
                                         cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                         stderr=subprocess.STDOUT, text=True, bufsize=1)
        self.linhas = queue.Queue()
        self.historico = []
        self.leitora = threading.Thread(target=self.ler, daemon=True)
        self.leitora.start()

    def ler(self):
        for linha in self.processo.stdout:
            self.historico.append(linha)
            self.linhas.put(linha)

    def esperar(self, trecho):
        while True:
            linha = self.linhas.get(timeout=30)
            if trecho in linha:
                return linha

    def enviar(self, texto):
        self.processo.stdin.write(texto + "\n")
        self.processo.stdin.flush()

    def parar(self, eof=False):
        if eof:
            self.processo.stdin.close()
        else:
            self.enviar("DESATIVAR")
        assert self.processo.wait(timeout=15) == 0, self.historico
        self.leitora.join(timeout=5)
        assert "Servidor desativado." in "".join(self.historico), self.historico

    def limpar(self):
        if self.processo.poll() is None:
            self.processo.kill()
        self.processo.wait(timeout=10)
        if DOCKER:
            subprocess.run(["docker", "rm", "-f", self.nome], capture_output=True, timeout=20)
        for stream in (self.processo.stdin, self.processo.stdout):
            if not stream.closed:
                stream.close()


@contextlib.contextmanager
def servidor(opcoes=()):
    processo = ServidorProcesso(opcoes)
    try:
        linha = processo.esperar("Servidor ouvindo na porta ")
        porta = int(linha.rsplit(" ", 1)[1])
        yield processo, porta
    finally:
        processo.limpar()


def main():
    if not (ROOT / "target/classes").is_dir():
        raise RuntimeError("Compile antes: mvn verify")
    with servidor() as (processo, porta):
        saida = executar("ProgramaCliente", ["127.0.0.1", porta],
                         "7\n1\n38\n27\n43\n3\n9\n82\n10\n1\n")
        conferir("[3, 9, 10, 27, 38, 43, 82]" in saida, "ordenacao manual em processos separados")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta],
                         "abc\n0\n200000001\n5\n9\n1\n-129\n127\n128\n-128\n0\n-1\n-1\n2\n-1\n0\n9\n3\n")
        conferir("[-128, -1, -1, 0]" in saida and saida.count("Entrada invalida") >= 7,
                 "validacao de tamanho, byte, modo e intervalo; limites e repetidos")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "50000\n2\n1\n")
        vetores = re.findall(r"\[(?:-?\d+(?:, )?)+\]", saida)
        vetor = ast.literal_eval(vetores[-1])
        conferir(len(vetor) == 50000 and vetor == sorted(vetor)
                 and vetor[0] == -128 and vetor[-1] == 127,
                 "preenchimento aleatorio e resultado completo de 50.000 elementos")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "1\n1\n42\n3\n")
        conferir("Ordenacao remota concluida." in saida and "[42]" not in saida,
                 "vetor unitario e opcao de nao exibir")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "", codigo=1)
        conferir("entrada foi encerrada" in saida, "EOF do cliente retorna falha explicita")
        processo.enviar("outro")
        conferir("Comando desconhecido" in processo.esperar("Comando desconhecido"),
                 "comando desconhecido preserva servidor")
        processo.parar()
        conferir(True, "DESATIVAR encerra servidor ocioso")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "1\n1\n1\n", codigo=1)
        conferir("Falha no cliente" in saida, "conexao recusada retorna falha")

    for classe, argumentos, trecho in [
        ("ProgramaCliente", [], "Uso:"),
        ("ProgramaCliente", ["127.0.0.1", "abc"], "Falha no cliente"),
        ("ProgramaCliente", ["127.0.0.1", 0], "Porta invalida"),
        ("ProgramaServidor", [], "Uso:"),
        ("ProgramaServidor", ["abc"], "Falha no servidor"),
        ("ProgramaServidor", [-1], "Falha no servidor"),
    ]:
        conferir(trecho in executar(classe, argumentos, codigo=1),
                 f"argumentos invalidos: {classe} {argumentos}")

    saida = executar("ProgramaServidor", [0], opcoes=["-XX:ActiveProcessorCount=1"], codigo=1)
    conferir("requer pelo menos 2 processadores" in saida, "regra de CPU da atividade 1 preservada")

    with servidor() as (processo, porta):
        with socket.create_connection(("127.0.0.1", porta), timeout=5) as conexao, \
                conexao.makefile("rb") as entrada:
            conexao.settimeout(5)
            conferir(entrada.read(4) == b"\xac\xed\x00\x05",
                     "servidor iniciou sessao sem cabecalho do cliente")
            processo.parar()
            conferir(not entrada.read(1), "DESATIVAR desbloqueia supervisora aguardando cabecalho")

    with servidor() as (processo, porta):
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "2\n2\n", codigo=1)
        conferir("entrada foi encerrada" in saida, "EOF apos ordenacao fecha sessao do cliente")
        saida = executar("ProgramaCliente", ["127.0.0.1", porta], "1\n1\n5\n1\n")
        conferir("[5]" in saida, "nova sessao funciona apos falha do cliente")
        processo.parar(eof=True)
        conferir(True, "EOF da console encerra servidor")
    print(f"{TOTAL} verificacoes E2E aprovadas.")


if __name__ == "__main__":
    main()
