package br.edu.grupo10.rede;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Cada destino e informado como um par host porta, inclusive para IPv6. */
public record Endereco(String host, int porta) {
    public Endereco {
        Objects.requireNonNull(host, "Host ausente.");
        host = host.trim();
        if (host.isEmpty()) throw new IllegalArgumentException("Host vazio.");
        if (porta < 1 || porta > 65535) throw new IllegalArgumentException("Porta invalida.");
    }

    public static List<Endereco> dosArgumentos(String[] args) {
        if (args.length == 0 || args.length % 2 != 0) {
            throw new IllegalArgumentException("Informe pares de host e porta.");
        }
        List<Endereco> destinos = new ArrayList<>();
        for (int i = 0; i < args.length; i += 2) {
            destinos.add(new Endereco(args[i], Integer.parseInt(args[i + 1])));
        }
        return List.copyOf(destinos);
    }
}
