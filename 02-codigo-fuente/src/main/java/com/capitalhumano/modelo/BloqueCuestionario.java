package com.capitalhumano.modelo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;

public class BloqueCuestionario {
    private Long id;
    private Integer numero;
    private Boolean completado;
    private Date fechaCompletado;
    private Cuestionario cuestionario;
    private final List<Pregunta> preguntas = new ArrayList<>();
    private final List<RespuestaCandidato> respuestas = new ArrayList<>();

    public BloqueCuestionario(Long id, Integer numero, Boolean completado, Date fechaCompletado) {
        this.id = id;
        this.numero = numero;
        this.completado = completado;
        this.fechaCompletado = fechaCompletado == null ? null : new Date(fechaCompletado.getTime());
    }

    public BloqueCuestionario(Integer numero, List<Pregunta> preguntas) {
        this(null, numero, false, null);
        if (preguntas != null) this.preguntas.addAll(preguntas);
    }

    public Long getId() { return id; }
    public Integer getNumero() { return numero; }
    public Boolean getCompletado() { return completado; }
    public Date getFechaCompletado() {
        return fechaCompletado == null ? null : new Date(fechaCompletado.getTime());
    }
    public Cuestionario getCuestionario() { return cuestionario; }
    public List<Pregunta> getPreguntas() { return Collections.unmodifiableList(preguntas); }
    public List<RespuestaCandidato> getRespuestas() { return Collections.unmodifiableList(respuestas); }

    public void setCuestionario(Cuestionario cuestionario) { this.cuestionario = cuestionario; }

    public void agregarPregunta(Pregunta pregunta) {
        if (pregunta != null && !preguntas.contains(pregunta)) preguntas.add(pregunta);
    }

    public void agregarRespuesta(RespuestaCandidato respuesta) {
        if (respuesta == null) throw new IllegalArgumentException("La respuesta es obligatoria.");
        if (!preguntas.contains(respuesta.getPregunta())) {
            throw new IllegalArgumentException("La respuesta debe corresponder a una pregunta de este bloque.");
        }
        for (RespuestaCandidato existente : respuestas) {
            if (Objects.equals(existente.getPregunta(), respuesta.getPregunta())) {
                throw new IllegalArgumentException("Ya existe una respuesta para esa pregunta.");
            }
        }
        respuestas.add(respuesta);
    }

    public void registrarSeleccion(RespuestaCandidato respuesta) {
        if (respuesta == null) throw new IllegalArgumentException("La respuesta es obligatoria.");
        if (Boolean.TRUE.equals(completado)) throw new IllegalStateException("El bloque ya fue confirmado.");
        respuestas.removeIf(r -> Objects.equals(r.getPregunta(), respuesta.getPregunta()));
        agregarRespuesta(respuesta);
    }

    public Boolean validarRespuestasCompletas() {
        if (preguntas.isEmpty()) return false;
        if (respuestas.size() != preguntas.size()) return false;
        for (Pregunta pregunta : preguntas) {
            long cantidad = respuestas.stream().filter(r -> pregunta.equals(r.getPregunta())
                    && pregunta.getOpciones().contains(r.getOpcionSeleccionada())).count();
            if (cantidad != 1) return false;
        }
        return true;
    }

    public void marcarCompletado() {
        if (!Boolean.TRUE.equals(validarRespuestasCompletas())) {
            throw new IllegalStateException("No se puede completar un bloque con respuestas pendientes.");
        }
        if (!Boolean.TRUE.equals(completado)) registrarConfirmacion(new Date());
    }

    public void registrarConfirmacion(Date fecha) {
        completado = true;
        fechaCompletado = new Date(fecha.getTime());
    }
}