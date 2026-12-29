package com.capitalhumano.dto;

import java.util.Objects;

/** Datos de la competencia que se muestran en el catálogo de preguntas. */
public final class CompetenciaDTO {
    private final String nombre;

    public CompetenciaDTO(String nombre) {
        this.nombre = Objects.requireNonNull(nombre);
    }

    public String getNombre() { return nombre; }
}
