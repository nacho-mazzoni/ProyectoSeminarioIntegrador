package com.seminario.heladeria.config;

import com.mercadopago.MercadoPagoConfig;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MPConfig {

    @Value("${mercadopago.access-token}")
    private String accessToken;

    @PostConstruct
    public void init() {
        if (accessToken != null && !accessToken.isBlank()) {
            MercadoPagoConfig.setAccessToken(accessToken);
            // Creating an order waits for Mercado Pago with stock reserved: better to fail soon than to pile up.
            MercadoPagoConfig.setConnectionTimeout(3000);
            MercadoPagoConfig.setConnectionRequestTimeout(3000);
            MercadoPagoConfig.setSocketTimeout(8000);
        }
    }
}
