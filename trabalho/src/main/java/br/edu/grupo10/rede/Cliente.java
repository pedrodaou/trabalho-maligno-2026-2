package br.edu.grupo10.rede;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/** Cliente de uma sessao, usado nesta entrega com um unico servidor. */
public final class Cliente implements AutoCloseable {
    private final Socket socket;
    private final Canal canal;

    public Cliente(String host, int porta) throws IOException {
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, porta), 5_000);
            socket.setSoTimeout(120_000);
            canal = new Canal(socket);
        } catch (IOException | RuntimeException erro) {
            socket.close();
            throw erro;
        }
    }

    public byte[] ordenar(byte[] vetor) throws IOException {
        if (vetor.length > Canal.LIMITE_ELEMENTOS) {
            throw new IllegalArgumentException("Vetor excede o limite de elementos.");
        }
        canal.enviar(new Comunicado.Ordenar(vetor));
        Comunicado resposta = canal.receber();
        if (!(resposta instanceof Comunicado.OrdenacaoPronta)) throw inesperada(resposta);
        canal.enviar(new Comunicado.BuscarResultado());
        resposta = canal.receber();
        if (resposta instanceof Comunicado.Resultado resultado) return resultado.vetor();
        throw inesperada(resposta);
    }

    private static IOException inesperada(Comunicado resposta) {
        return new IOException(resposta instanceof Comunicado.Erro erro
                ? erro.mensagem() : "Resposta inesperada do servidor.");
    }

    @Override
    public void close() throws IOException {
        try { canal.enviar(new Comunicado.Encerrar()); }
        finally { socket.close(); }
    }
}
