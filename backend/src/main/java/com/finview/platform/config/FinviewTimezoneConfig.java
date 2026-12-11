package com.finview.platform.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

/**
 * Ensures all backend timestamps are stored and serialized in UTC (with explicit 'Z' suffix)
 * so the frontend consistently converts UTC -> Asia/Kolkata (IST) without double conversion.
 */
@Configuration
public class FinviewTimezoneConfig {

    private static final DateTimeFormatter UTC_ISO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");

    @PostConstruct
    public void initUtcTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer utcLocalDateTimeSerializerCustomizer() {
        return builder -> {
            builder.timeZone(TimeZone.getTimeZone(ZoneOffset.UTC));
            builder.serializerByType(LocalDateTime.class, new JsonSerializer<LocalDateTime>() {
                @Override
                public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers)
                        throws IOException {
                    if (value == null) {
                        gen.writeNull();
                    } else {
                        gen.writeString(value.format(UTC_ISO_FORMATTER));
                    }
                }
            });
        };
    }
}
