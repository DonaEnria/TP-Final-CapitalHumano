package com.capitalhumano.modelo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** Resultado de una competencia requerida para el puesto evaluado. */
public class Resultado {
    private Long id;
    private Double puntajeObtenido;
    private final Double puntajeRequerido;
    private Date fechaCalculo;
    private final CompetenciaRequerida competenciaRequerida;
    private final List<ResultadoFactor> resultadosFactor = new ArrayList<>();
    private Boolean cumplimientoHistorico;

    public Resultado(CompetenciaRequerida competenciaRequerida) {
        if (competenciaRequerida == null) {
            throw new IllegalArgumentException("La competencia requerida es obligatoria.");
        }
        this.competenciaRequerida = competenciaRequerida;
        this.puntajeRequerido = competenciaRequerida.getPuntajeMinimo();
    }

    /** Reconstruye la fila de ResultadoCompetencia persistida al completar el cuestionario. */
    public static Resultado restaurar(
            CompetenciaRequerida requerida,
            long id,
            double puntaje,
            Date fecha,
            boolean cumplioMinimo) {

        Resultado resultado = new Resultado(requerida);

        resultado.id = id;
        resultado.puntajeObtenido = puntaje;
        resultado.fechaCalculo = copiaFecha(fecha);
        resultado.cumplimientoHistorico = cumplioMinimo;

        return resultado;
    }

    private static Date copiaFecha(Date fecha) { return fecha == null ? null : new Date(fecha.getTime()); }

    public Long getId() { return id; }
    public Double getPuntajeObtenido() { return puntajeObtenido; }
    public Double getPuntajeRequerido() { return puntajeRequerido; }
    public Date getFechaCalculo() {
        return fechaCalculo == null ? null : new Date(fechaCalculo.getTime());
    }
    public CompetenciaRequerida getCompetenciaRequerida() { return competenciaRequerida; }
    public List<ResultadoFactor> getResultadosFactor() {
        return Collections.unmodifiableList(resultadosFactor);
    }

    public void agregarResultadoFactor(ResultadoFactor resultadoFactor) {
        if (resultadoFactor != null && !resultadosFactor.contains(resultadoFactor)) {
            resultadosFactor.add(resultadoFactor);
        }
    }

    /** Promedia los puntajes de los factores incluidos en esta competencia. */
    public Double calcularPuntaje() {
        if (resultadosFactor.isEmpty()) {
            puntajeObtenido = 0.0;
        } else {
            double suma = 0.0;
            for (ResultadoFactor factor : resultadosFactor) {
                Double puntaje = factor.getPuntajeObtenido();
                if (puntaje == null) puntaje = factor.calcularPuntajeFactor();
                suma += puntaje;
            }
            puntajeObtenido = suma / resultadosFactor.size();
        }
        fechaCalculo = new Date();
        return puntajeObtenido;
    }

    public Boolean cumpleMinimo() {

        if (cumplimientoHistorico != null) {
            return cumplimientoHistorico;
        }

        if (puntajeObtenido == null) {
            calcularPuntaje();
        }

        return puntajeObtenido >= puntajeRequerido;
    }
}
