package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Candidato;
import java.util.List;

/** Operaciones de persistencia y consulta de candidatos. */
public interface CandidatoDAO {

    void crearCandidato(Candidato candidato);

    void modificarCandidato(Candidato candidato);

    Candidato obtenerCandidato(String tipoDoc, String nroDoc);

    List<Candidato> buscarActivos(List<Candidato> candidatosAEvaluar);

    List<Candidato> buscarCandidatos(String apellido, String nombre, Integer nroCandidato);

    List<Candidato> buscarConCuestionarios();
}
