package com.seminario.heladeria.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DatosTransferenciaTest {

    private static final String WHATSAPP = "+12025550123";

    @Test
    void alcanzaConElAliasOElCbu() {
        assertThat(new DatosTransferencia(" mi.alias ", "", "Rumba", WHATSAPP).datos()).hasValueSatisfying(d -> {
            assertThat(d.alias()).isEqualTo("mi.alias");
            assertThat(d.cbu()).isNull();
        });
        assertThat(new DatosTransferencia("", "0000000000000000000000", "", WHATSAPP).datos()).isPresent();
    }

    @Test
    void sinCuentaOSinWhatsapp_noSeOfrece() {
        assertThat(new DatosTransferencia("", " ", "Rumba", WHATSAPP).datos()).isEmpty();
        assertThat(new DatosTransferencia("mi.alias", "", "", "").datos()).isEmpty();
        assertThat(new DatosTransferencia("mi.alias", "", "", "no es un numero").datos()).isEmpty();
    }
}
