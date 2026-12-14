package com.seminario.heladeria.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelefonoWhatsappTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "351 234-5678        | +5493512345678",
            "0351 15 234 5678    | +5493512345678",
            "(0351) 15-234-5678  | +5493512345678",
            "+54 9 351 234 5678  | +5493512345678",
            "+54 351 234 5678    | +5493512345678",
            "+54 351 15 234 5678 | +5493512345678",
            "5493512345678       | +5493512345678",
            "9 351 234 5678      | +5493512345678",
            "11 1234-5678        | +5491112345678",
            "011 15 1234 5678    | +5491112345678",
            "+54 9 11 1234 5678  | +5491112345678",
            "3543 15 123456      | +5493543123456",
            "2954 123456         | +5492954123456",
            "0054 9 351 2345678  | +5493512345678",
            "+598 99 123 456     | +59899123456",
    })
    void normaliza(String entrada, String esperado) {
        assertThat(TelefonoWhatsapp.normalizar(entrada)).isEqualTo(esperado);
    }

    @Test
    void vacioEsNull() {
        assertThat(TelefonoWhatsapp.normalizar(null)).isNull();
        assertThat(TelefonoWhatsapp.normalizar("   ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"15 1234 5678", "234 5678", "4234567"})
    void sinCodigoDeArea(String entrada) {
        assertThatThrownBy(() -> TelefonoWhatsapp.normalizar(entrada))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("código de área");
    }

    @ParameterizedTest
    @ValueSource(strings = {"hola", "351 234 5678 int 2", "5123456789", "1234567890", "35123456789012", "+0 123"})
    void invalidos(String entrada) {
        assertThatThrownBy(() -> TelefonoWhatsapp.normalizar(entrada)).isInstanceOf(IllegalArgumentException.class);
        assertThat(TelefonoWhatsapp.esValido(entrada)).isFalse();
    }
}
