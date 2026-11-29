package br.edu.grupo10.rede;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Coordena servidores independentes; ordenacoes e merges sao executados remotamente. */
public final class ClienteDistribuido implements AutoCloseable {
    private final List<Cliente> clientes = new ArrayList<>();
    private final List<InetSocketAddress> destinos;
    private final int[] capacidades;
    private boolean fechado;

    public ClienteDistribuido(List<Endereco> enderecos) throws IOException {
        destinos = resolver(enderecos);
        capacidades = new int[destinos.size()];
        try {
            for (int i = 0; i < destinos.size(); i++) {
                InetSocketAddress destino = destinos.get(i);
                Cliente cliente = new Cliente(destino.getAddress().getHostAddress(), destino.getPort());
                clientes.add(cliente);
                capacidades[i] = cliente.capacidade();
            }
        } catch (IOException | RuntimeException erro) {
            abortar(erro);
            throw erro;
        }
    }

    private static List<InetSocketAddress> resolver(List<Endereco> enderecos) throws IOException {
        Objects.requireNonNull(enderecos, "Enderecos ausentes.");
        if (enderecos.isEmpty()) throw new IllegalArgumentException("Informe ao menos um servidor.");
        HashSet<InetSocketAddress> unicos = new HashSet<>();
        for (Endereco endereco : enderecos) {
            InetSocketAddress resolvido = new InetSocketAddress(
                    InetAddress.getByName(endereco.host()), endereco.porta());
            if (!unicos.add(resolvido)) throw new IllegalArgumentException("Servidor duplicado: " + endereco);
        }
        // Ordem global evita dois clientes reservarem servidores em ordens opostas.
        return unicos.stream().sorted(Comparator
                .comparing((InetSocketAddress e) -> e.getAddress().getHostAddress())
                .thenComparingInt(InetSocketAddress::getPort)).toList();
    }

    public int[] capacidades() { return capacidades.clone(); }

    public List<InetSocketAddress> destinos() { return destinos; }

    public byte[] ordenar(byte[] entrada) throws IOException {
        if (fechado) throw new IllegalStateException("Cliente distribuido encerrado.");
        Objects.requireNonNull(entrada, "Vetor ausente.");
        if (entrada.length > Canal.LIMITE_ELEMENTOS) {
            throw new IllegalArgumentException("Vetor excede o limite de elementos.");
        }
        try {
            int[] tamanhos = Particionamento.calcular(entrada.length, capacidades);
            List<Cliente> ativos = new ArrayList<>();
            int inicio = 0;
            // Envia todas as partes antes de aguardar qualquer ordenacao.
            for (int i = 0; i < tamanhos.length; i++) {
                int fim = inicio + tamanhos[i];
                if (tamanhos[i] > 0) {
                    Cliente cliente = clientes.get(i);
                    cliente.solicitarOrdenacao(Arrays.copyOfRange(entrada, inicio, fim));
                    ativos.add(cliente);
                }
                inicio = fim;
            }
            List<byte[]> partes = new ArrayList<>();
            for (Cliente cliente : ativos) partes.add(cliente.receberResultado());
            while (partes.size() > 1) {
                int pares = partes.size() / 2;
                // Cada par usa uma sessao diferente nesta rodada.
                for (int i = 0; i < pares; i++) {
                    clientes.get(i).solicitarMergeamento(partes.get(2 * i), partes.get(2 * i + 1));
                }
                List<byte[]> proximas = new ArrayList<>();
                for (int i = 0; i < pares; i++) proximas.add(clientes.get(i).receberResultado());
                if (partes.size() % 2 != 0) proximas.add(partes.get(partes.size() - 1));
                partes = proximas;
            }
            byte[] resultado = partes.isEmpty() ? new byte[0] : partes.get(0);
            validarResultado(entrada, resultado);
            return resultado;
        } catch (IOException | RuntimeException erro) {
            abortar(erro);
            throw erro;
        }
    }

    private static void validarResultado(byte[] entrada, byte[] resultado) throws IOException {
        if (entrada.length != resultado.length) throw new IOException("Tamanho final incorreto.");
        int[] frequencias = new int[256];
        for (byte valor : entrada) frequencias[valor + 128]++;
        for (int i = 0; i < resultado.length; i++) {
            if (i > 0 && resultado[i - 1] > resultado[i]) throw new IOException("Resultado desordenado.");
            frequencias[resultado[i] + 128]--;
        }
        for (int frequencia : frequencias) {
            if (frequencia != 0) throw new IOException("Resultado alterou os elementos da entrada.");
        }
    }

    private void abortar(Throwable causa) {
        fechado = true;
        for (Cliente cliente : clientes) {
            try { cliente.abortar(); } catch (IOException erro) { causa.addSuppressed(erro); }
        }
    }

    @Override
    public void close() throws IOException {
        if (fechado) return;
        fechado = true;
        IOException falha = null;
        for (Cliente cliente : clientes) {
            try { cliente.close(); }
            catch (IOException erro) {
                if (falha == null) falha = erro;
                else falha.addSuppressed(erro);
            }
        }
        if (falha != null) throw falha;
    }
}
