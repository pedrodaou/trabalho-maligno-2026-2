package br.edu.grupo10.app;

import br.edu.grupo10.rede.Canal;
import br.edu.grupo10.rede.ClienteDistribuido;
import br.edu.grupo10.rede.Endereco;
import br.edu.grupo10.rede.Particionamento;

import java.util.List;

/** Entrada e preenchimento ficam no cliente; a ordenacao e executada no servidor. */
public final class ProgramaCliente {
    private ProgramaCliente() { }

    public static void main(String[] args) {
        if (args.length == 0 || args.length % 2 != 0) {
            System.err.println("Uso: ProgramaCliente <IP-ou-host> <porta> [<IP-ou-host> <porta> ...]");
            System.exit(1);
        }
        try (Teclado teclado = new Teclado()) {
            List<Endereco> destinos = Endereco.dosArgumentos(args);
            byte[] vetor = ConsoleVetores.lerVetor(teclado, Canal.LIMITE_ELEMENTOS);
            try (ClienteDistribuido cliente = new ClienteDistribuido(destinos)) {
                int[] capacidades = cliente.capacidades();
                int[] tamanhos = Particionamento.calcular(vetor.length, capacidades);
                for (int i = 0; i < capacidades.length; i++) {
                    System.out.printf("Servidor %s: capacidade=%d, elementos=%d%n",
                            cliente.destinos().get(i), capacidades[i], tamanhos[i]);
                }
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
