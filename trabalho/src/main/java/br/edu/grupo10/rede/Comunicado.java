package br.edu.grupo10.rede;

import java.io.Serializable;
import java.util.Objects;

/** Mensagens do protocolo: uma operacao por vez, seguida da busca do resultado. */
public abstract sealed class Comunicado implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final class ConsultarCapacidade extends Comunicado {
        private static final long serialVersionUID = 1L;
    }

    public static final class Capacidade extends Comunicado {
        private static final long serialVersionUID = 1L;
        private final int threadsOrdenadoras;
        public Capacidade(int threadsOrdenadoras) {
            if (threadsOrdenadoras < 1) throw new IllegalArgumentException("Capacidade invalida.");
            this.threadsOrdenadoras = threadsOrdenadoras;
        }
        public int threadsOrdenadoras() { return threadsOrdenadoras; }
    }

    public static final class Ordenar extends Comunicado {
        private static final long serialVersionUID = 1L;
        private final byte[] vetor;
        public Ordenar(byte[] vetor) { this.vetor = Objects.requireNonNull(vetor).clone(); }
        public byte[] vetor() { return vetor.clone(); }
    }

    public static final class Mergear extends Comunicado {
        private static final long serialVersionUID = 1L;
        private final byte[] esquerda;
        private final byte[] direita;
        public Mergear(byte[] esquerda, byte[] direita) {
            this.esquerda = Objects.requireNonNull(esquerda).clone();
            this.direita = Objects.requireNonNull(direita).clone();
        }
        public byte[] esquerda() { return esquerda.clone(); }
        public byte[] direita() { return direita.clone(); }
    }

    public static final class BuscarResultado extends Comunicado {
        private static final long serialVersionUID = 1L;
    }

    public static final class Encerrar extends Comunicado {
        private static final long serialVersionUID = 1L;
    }

    public static final class OrdenacaoPronta extends Comunicado {
        private static final long serialVersionUID = 1L;
    }

    public static final class MergeamentoPronto extends Comunicado {
        private static final long serialVersionUID = 1L;
    }

    /** A unica informacao de uma resposta de resultado e o vetor resultante. */
    public static final class Resultado extends Comunicado {
        private static final long serialVersionUID = 1L;
        private final byte[] vetor;
        public Resultado(byte[] vetor) { this.vetor = Objects.requireNonNull(vetor).clone(); }
        public byte[] vetor() { return vetor.clone(); }
    }

    public static final class Erro extends Comunicado {
        private static final long serialVersionUID = 1L;
        private final String mensagem;
        public Erro(String mensagem) { this.mensagem = Objects.requireNonNull(mensagem); }
        public String mensagem() { return mensagem; }
    }
}
