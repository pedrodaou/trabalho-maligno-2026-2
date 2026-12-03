#!/usr/bin/env python3
"""E2E opt-in de memoria: ordena ate 200 milhoes em tres servidores reais."""
import argparse
import contextlib
import re
import time

import testar_distribuido as base


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--elementos", type=int, default=200_000_000)
    args = parser.parse_args()
    if not 1 <= args.elementos <= 200_000_000:
        parser.error("Informe entre 1 e 200000000 elementos.")
    inicio = time.perf_counter()
    with contextlib.ExitStack() as pilha:
        servidores = [pilha.enter_context(base.servidor([
            "-Xmx3g", f"-XX:ActiveProcessorCount={cpus}",
        ])) for cpus in (2, 3, 5)]
        destinos = [item for _, porta in servidores for item in ("127.0.0.1", porta)]
        saida = base.executar("ProgramaCliente", destinos,
                              f"{args.elementos}\n2\n3\n", opcoes=["-Xmx3g"], prazo=300)
        distribuicao = [(int(peso), int(tamanho)) for peso, tamanho in re.findall(
            r"capacidade=(\d+), elementos=(\d+)", saida)]
        assert len(distribuicao) == 3, saida
        assert sorted(peso for peso, _ in distribuicao) == [1, 2, 4], saida
        assert sum(tamanho for _, tamanho in distribuicao) == args.elementos, saida
        for peso, tamanho in distribuicao:
            piso = args.elementos * peso // 7
            assert tamanho in (piso, piso + 1), saida
        assert "Ordenacao remota concluida." in saida, saida
        assert "Falha" not in saida and "Memoria insuficiente" not in saida, saida
        # A mensagem de sucesso ocorre depois da validacao de ordem e frequencias
        # de todos os elementos feita por ClienteDistribuido.validarResultado.
        print(saida, end="")
        for processo, _ in servidores:
            processo.parar()
    print(f"\nE2E aprovado: {args.elementos} elementos, tres servidores, "
          f"ordem e frequencias verificadas; {time.perf_counter() - inicio:.1f} s.")


if __name__ == "__main__":
    main()
