package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/** WSAA access ticket (token + sign, valid ~12 h), kept across restarts. See V16. */
@Entity
@Table(name = "arca_ticket_acceso")
@IdClass(ArcaTicketAcceso.Clave.class)
public class ArcaTicketAcceso {

    @Id
    @Column(length = 30)
    private String servicio;

    @Id
    @Column(length = 15)
    private String ambiente;

    @Column(nullable = false, columnDefinition = "text")
    private String token;

    @Column(nullable = false, columnDefinition = "text")
    private String sign;

    @Column(nullable = false)
    private Instant vence;

    public ArcaTicketAcceso() {}

    public ArcaTicketAcceso(String servicio, String ambiente, String token, String sign, Instant vence) {
        this.servicio = servicio;
        this.ambiente = ambiente;
        this.token = token;
        this.sign = sign;
        this.vence = vence;
    }

    public String getServicio() { return servicio; }
    public String getAmbiente() { return ambiente; }
    public String getToken() { return token; }
    public String getSign() { return sign; }
    public Instant getVence() { return vence; }

    public static class Clave implements Serializable {
        private String servicio;
        private String ambiente;

        public Clave() {}

        public Clave(String servicio, String ambiente) {
            this.servicio = servicio;
            this.ambiente = ambiente;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Clave c && Objects.equals(servicio, c.servicio) && Objects.equals(ambiente, c.ambiente);
        }

        @Override
        public int hashCode() {
            return Objects.hash(servicio, ambiente);
        }
    }
}
