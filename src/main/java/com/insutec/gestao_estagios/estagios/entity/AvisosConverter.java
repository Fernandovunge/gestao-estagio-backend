package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Avisos guardados como texto "ATRASO,FORA_DO_LOCAL", por ordem do enum. */
@Converter
public class AvisosConverter implements AttributeConverter<Set<Aviso>, String> {

    @Override
    public String convertToDatabaseColumn(Set<Aviso> avisos) {
        if (avisos == null || avisos.isEmpty()) {
            return null;
        }
        return EnumSet.copyOf(avisos).stream().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<Aviso> convertToEntityAttribute(String texto) {
        if (texto == null || texto.isBlank()) {
            return EnumSet.noneOf(Aviso.class);
        }
        return Arrays.stream(texto.split(","))
                .map(String::trim)
                .map(Aviso::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Aviso.class)));
    }
}
