package br.edu.grupo10.rede;

import java.io.*;
import java.net.Socket;

/** Fronteira de serializacao compartilhada pelo cliente e pelo servidor. */
public final class Canal implements AutoCloseable {
    public static final int LIMITE_ELEMENTOS = 200_000_000;
    private final ObjectOutputStream saida;
    private final ObjectInputStream entrada;

    public Canal(Socket socket) throws IOException {
        // Ambos enviam o cabecalho antes de esperar pelo cabecalho remoto.
        saida = new ObjectOutputStream(socket.getOutputStream());
        saida.flush();
        entrada = new ObjectInputStream(socket.getInputStream());
        entrada.setObjectInputFilter(info -> {
            if (info.depth() > 8 || info.arrayLength() > LIMITE_ELEMENTOS) {
                return ObjectInputFilter.Status.REJECTED;
            }
            Class<?> tipo = info.serialClass();
            if (tipo == null) return ObjectInputFilter.Status.UNDECIDED;
            return tipo == byte[].class || Comunicado.class.isAssignableFrom(tipo)
                    ? ObjectInputFilter.Status.ALLOWED : ObjectInputFilter.Status.REJECTED;
        });
    }

    public Comunicado receber() throws IOException {
        try {
            Object objeto = entrada.readObject();
            if (!(objeto instanceof Comunicado mensagem)) {
                throw new IOException("Objeto recebido nao e um Comunicado.");
            }
            return mensagem;
        } catch (ClassNotFoundException erro) {
            throw new IOException("Mensagem desconhecida.", erro);
        }
    }

    public void enviar(Comunicado mensagem) throws IOException {
        saida.writeObject(mensagem);
        // Evita reter todos os vetores de uma sessao no cache de serializacao.
        saida.reset();
        saida.flush();
    }

    @Override
    public void close() throws IOException {
        try { entrada.close(); } finally { saida.close(); }
    }
}
