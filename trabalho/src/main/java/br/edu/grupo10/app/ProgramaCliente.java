package br.edu.grupo10.app;

import br.edu.grupo10.rede.Canal;
import br.edu.grupo10.rede.Cliente;

/** Entrada e preenchimento ficam no cliente; a ordenacao e executada no servidor. */
public final class ProgramaCliente {
    private ProgramaCliente() { }

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Uso: ProgramaCliente <IP-ou-host> <porta>");
            System.exit(1);
        }
        try (Teclado teclado = new Teclado()) {
            int porta = Integer.parseInt(args[1]);
            if (porta < 1 || porta > 65535) throw new IllegalArgumentException("Porta invalida.");
            byte[] vetor = ConsoleVetores.lerVetor(teclado, Canal.LIMITE_ELEMENTOS);
            try (Cliente cliente = new Cliente(args[0], porta)) {
                byte[] resultado = cliente.ordenar(vetor);
                System.out.println("Ordenacao remota concluida.");
                ConsoleVetores.oferecerImpressao(teclado, resultado);
            }
        } catch (Exception erro) {
            System.err.println("Falha no cliente: " + erro.getMessage());
            System.exit(1);
        } catch (OutOfMemoryError erro) {
            ConsoleVetores.informarFaltaDeMemoria();
            System.exit(1);
        }
    }
}
