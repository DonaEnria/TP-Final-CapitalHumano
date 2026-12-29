package com.capitalhumano.persistencia;

import com.capitalhumano.dto.EvaluacionDTO;
import com.capitalhumano.modelo.Evaluacion;
import java.util.List;

/** Operaciones de persistencia de evaluaciones de un puesto. */
public interface EvaluacionDAO {

    void guardar(Evaluacion evaluacion);

    void guardarConCuestionarios(Evaluacion evaluacion, Runnable guardarCuestionarios);

    /** Recupera la evaluación con su puesto, sin volver a cargar sus cuestionarios. */
    Evaluacion obtenerPorId(long id);

    List<EvaluacionDTO> obtenerEvaluacionesPorPuesto(String codigoPuesto);
}
