package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.dto.request.ReceptorRequest;
import com.seminario.heladeria.entity.Comprobante;
import com.seminario.heladeria.entity.CondicionIvaReceptor;
import com.seminario.heladeria.entity.TipoComprobante;
import com.seminario.heladeria.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Customer data of an invoice and the VAT split of a price. */
class ReceptorFacturaTest {

    private static final BigDecimal TOPE = new BigDecimal("10000000");

    private static ReceptorRequest receptor(String condicion, String tipo, String numero, String nombre) {
        ReceptorRequest r = new ReceptorRequest();
        r.setCondicionIva(condicion);
        r.setDocTipo(tipo);
        r.setDocNumero(numero);
        r.setNombre(nombre);
        return r;
    }

    @Test
    void sinDatos_esConsumidorFinalSinIdentificar_facturaB() {
        ReceptorFactura r = ReceptorFactura.de(null, new BigDecimal("1000"), TOPE);
        assertThat(r.docTipo()).isEqualTo(Comprobante.DOC_SIN_IDENTIFICAR);
        assertThat(r.condicion().factura()).isEqualTo(TipoComprobante.FACTURA_B);
    }

    @Test
    void responsableInscripto_necesitaCuitValidoYRazonSocial_facturaA() {
        ReceptorFactura r = ReceptorFactura.de(receptor("RESPONSABLE_INSCRIPTO", "CUIT", "30-71234567-1", "Kiosco SA"),
                new BigDecimal("1000"), TOPE);
        assertThat(r.docTipo()).isEqualTo(Comprobante.DOC_CUIT);
        assertThat(r.docNro()).isEqualTo(30712345671L);
        assertThat(r.condicion()).isEqualTo(CondicionIvaReceptor.RESPONSABLE_INSCRIPTO);
        assertThat(r.condicion().factura()).isEqualTo(TipoComprobante.FACTURA_A);

        assertThatThrownBy(() -> ReceptorFactura.de(receptor("RESPONSABLE_INSCRIPTO", "CUIT", " ", "X"), BigDecimal.TEN, TOPE))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("CUIT");
        assertThatThrownBy(() -> ReceptorFactura.de(receptor("RESPONSABLE_INSCRIPTO", "DNI", "30123456", "X"), BigDecimal.TEN, TOPE))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("CUIT");
        assertThatThrownBy(() -> ReceptorFactura.de(receptor("RESPONSABLE_INSCRIPTO", "CUIT", "30712345672", "X"), BigDecimal.TEN, TOPE))
                .isInstanceOf(BusinessRuleException.class).hasMessage("El CUIT no es válido");
        assertThatThrownBy(() -> ReceptorFactura.de(receptor("MONOTRIBUTO", "CUIT", "20123456786", " "), BigDecimal.TEN, TOPE))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("razón social");
    }

    @Test
    void consumidorFinalConDni() {
        ReceptorFactura r = ReceptorFactura.de(receptor(null, "dni", "30.123.456", null), BigDecimal.TEN, TOPE);
        assertThat(r.docTipo()).isEqualTo(Comprobante.DOC_DNI);
        assertThat(r.docNro()).isEqualTo(30123456L);
        assertThatThrownBy(() -> ReceptorFactura.de(receptor(null, "DNI", "123", null), BigDecimal.TEN, TOPE))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void desdeElTope_hayQueIdentificarAlConsumidorFinal() {
        assertThatThrownBy(() -> ReceptorFactura.de(null, TOPE, TOPE))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("identificar");
        assertThat(ReceptorFactura.de(receptor(null, "DNI", "30123456", null), TOPE, TOPE).docNro()).isEqualTo(30123456L);
    }

    @Test
    void cuit_digitoVerificador() {
        assertThat(ReceptorFactura.cuitValido("20123456786")).isTrue();
        assertThat(ReceptorFactura.cuitValido("30712345671")).isTrue();
        assertThat(ReceptorFactura.cuitValido("20123456787")).isFalse();
        assertThat(ReceptorFactura.cuitValido("2012345678")).isFalse();
    }

    @Test
    void importes_elNetoYElIvaSumanElTotal() {
        ImportesIva i = ImportesIva.deTotal(new BigDecimal("1000"));
        assertThat(i.neto()).isEqualByComparingTo("826.45");
        assertThat(i.iva()).isEqualByComparingTo("173.55");
        ImportesIva j = ImportesIva.deTotal(new BigDecimal("3333.33"));
        assertThat(j.neto().add(j.iva())).isEqualByComparingTo("3333.33");
    }

    @Test
    void esperasEntreReintentos() {
        assertThat(EmisorComprobantes.espera(1).toMinutes()).isEqualTo(1);
        assertThat(EmisorComprobantes.espera(2).toMinutes()).isEqualTo(5);
        assertThat(EmisorComprobantes.espera(3).toMinutes()).isEqualTo(30);
        assertThat(EmisorComprobantes.espera(9).toMinutes()).isEqualTo(60);
    }
}
