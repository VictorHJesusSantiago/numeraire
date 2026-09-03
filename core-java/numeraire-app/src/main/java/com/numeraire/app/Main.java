package com.numeraire.app;

/** The command line. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        String command = args.length == 0 ? "demo" : args[0];
        switch (command) {
            case "demo" -> new Demo().run();
            case "help", "--help", "-h" -> usage();
            default -> {
                System.err.println("comando desconhecido: " + command);
                usage();
                System.exit(2);
            }
        }
    }

    private static void usage() {
        System.out.println("""
                numeraire -- plataforma bancaria

                uso: numeraire <comando>

                comandos:
                  demo    percorre um Pix do QR Code ao balancete, narrado
                  help    esta mensagem
                """);
    }
}
