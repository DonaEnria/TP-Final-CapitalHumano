package com.capitalhumano.dto;

import java.util.Objects;

/** Fila de la grilla del CU021. Solo la ponderación se puede editar. */
public final class OpcionRespuestaDTO {
    private final Long id;
    private final String texto;
    private Double puntaje;
    private final Integer orden;

    public OpcionRespuestaDTO(Long id, String texto, Double puntaje, Integer orden) {
        this.id = Objects.requireNonNull(id);
        this.texto = Objects.requireNonNull(texto);
        this.puntaje = puntaje;
        this.orden = Objects.requireNonNull(orden);
    }

    public Long getId() { return id; }
    public String getTexto() { return texto; }
    public Double getPuntaje() { return puntaje; }
    public Integer getOrden() { return orden; }
    public void setPuntaje(Double puntaje) { this.puntaje = puntaje; }
}
