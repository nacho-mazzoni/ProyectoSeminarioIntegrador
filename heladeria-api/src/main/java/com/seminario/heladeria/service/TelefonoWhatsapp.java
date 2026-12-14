package com.seminario.heladeria.service;

/**
 * Turns the phone a customer types into the E.164 number WhatsApp needs ("+5493512345678").
 *
 * <p>Accepts the usual Argentine ways of writing a mobile: "351 234-5678", "0351 15 234 5678",
 * "+54 9 351 234 5678", "11 1234 5678"... (the trunk "0", the mobile "15" and the "9" after the
 * country code are handled). Numbers with another country code are kept as they are. Anything
 * that cannot be read as a mobile is rejected with a message the customer understands.</p>
 */
public final class TelefonoWhatsapp {

    private static final String SIN_CODIGO_DE_AREA = "Incluí el código de área (por ejemplo: 351 234 5678)";
    private static final String INVALIDO = "El WhatsApp no parece un celular válido (por ejemplo: 351 234 5678)";

    private TelefonoWhatsapp() {}

    /**
     * @return the number in E.164, or null when {@code texto} is empty
     * @throws IllegalArgumentException with a message for the customer when it is not a valid mobile
     */
    public static String normalizar(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.trim();
        if (!t.matches("[+()0-9 .\\-/]+")) throw new IllegalArgumentException(INVALIDO);
        boolean internacional = t.startsWith("+") || t.startsWith("00");
        String digitos = t.replaceAll("\\D", "");
        if (t.startsWith("00")) digitos = digitos.substring(2);

        String nacional;
        if (internacional) {
            if (!digitos.startsWith("54")) {
                // Another country: E.164 allows up to 15 digits.
                if (digitos.length() < 8 || digitos.length() > 15 || digitos.startsWith("0")) {
                    throw new IllegalArgumentException(INVALIDO);
                }
                return "+" + digitos;
            }
            nacional = digitos.substring(2);
        } else if (digitos.startsWith("54") && digitos.length() >= 12) {
            nacional = digitos.substring(2); // "54 9 351 ..." typed without the "+"
        } else {
            nacional = digitos;
        }
        return "+549" + argentino(nacional);
    }

    /** True when {@code texto} is empty or can be normalized. */
    public static boolean esValido(String texto) {
        try {
            normalizar(texto);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The 10 digits of an Argentine number: area code + subscriber, without "0", "9" nor "15". */
    private static String argentino(String n) {
        if (n.length() == 11 && n.startsWith("9")) n = n.substring(1);   // 9 351 234 5678
        if (n.startsWith("0")) n = n.substring(1);                         // 0351 ...
        if (n.length() == 12) {                                            // 351 15 234 5678
            String sin15 = null;
            for (int largoArea = 2; largoArea <= 4 && sin15 == null; largoArea++) {
                if (n.startsWith("15", largoArea)) {
                    sin15 = n.substring(0, largoArea) + n.substring(largoArea + 2);
                }
            }
            if (sin15 == null) throw new IllegalArgumentException(INVALIDO);
            n = sin15;
        }
        if (n.length() < 10) throw new IllegalArgumentException(SIN_CODIGO_DE_AREA);
        if (n.length() > 10) throw new IllegalArgumentException(INVALIDO);
        // Area codes start with 11, 2 or 3; "15 1234 5678" is a mobile without its area code.
        if (n.startsWith("15")) throw new IllegalArgumentException(SIN_CODIGO_DE_AREA);
        char primero = n.charAt(0);
        if (primero != '1' && primero != '2' && primero != '3') throw new IllegalArgumentException(INVALIDO);
        if (primero == '1' && !n.startsWith("11")) throw new IllegalArgumentException(INVALIDO);
        return n;
    }
}
