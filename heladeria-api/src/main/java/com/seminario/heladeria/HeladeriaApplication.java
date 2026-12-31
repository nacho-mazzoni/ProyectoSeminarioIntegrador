package com.seminario.heladeria;

import com.seminario.heladeria.config.ZonaHoraria;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class HeladeriaApplication {

    public static void main(String[] args) {
        // "Today" (cash register, sales, invoices) and the database session follow it even if the server is in UTC.
        TimeZone.setDefault(TimeZone.getTimeZone(ZonaHoraria.ARGENTINA));
        SpringApplication.run(HeladeriaApplication.class, args);
    }
}
