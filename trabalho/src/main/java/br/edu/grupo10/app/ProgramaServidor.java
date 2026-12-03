package br.edu.grupo10.app;

import br.edu.grupo10.rede.Servidor;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public final class ProgramaServidor {
    private ProgramaServidor() { }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Uso: ProgramaServidor <porta>");
            System.exit(1);
        }
        try (Servidor servidor = new Servidor(Integer.parseInt(args[0]), true);
             BufferedReader teclado = new BufferedReader(new InputStreamReader(System.in))) {
            servidor.iniciar();
            System.out.println("Servidor ouvindo na porta " + servidor.porta());
            System.out.println("Digite DESATIVAR para encerrar.");
            String comando;
            while ((comando = teclado.readLine()) != null) {
                if (comando.trim().equalsIgnoreCase("DESATIVAR")) break;
                System.out.println("Comando desconhecido. Digite DESATIVAR.");
            }
        } catch (Exception erro) {
            System.err.println("Falha no servidor: " + erro.getMessage());
            System.exit(1);
        }
        System.out.println("Servidor desativado.");
    }
}
