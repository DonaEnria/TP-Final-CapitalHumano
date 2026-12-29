package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.RegistroAuditoria;
import com.capitalhumano.modelo.RegistroEjecucion;
import java.util.List;

/** Registro de operaciones auditadas y de eventos de ejecución de cuestionarios. */
public interface AuditoriaDAO {

    void registrarAuditoria(RegistroAuditoria registro);

    /** El registro debe identificar el cuestionario al que pertenece el evento. */
    void registrarEjecucion(RegistroEjecucion registro);

    /** Devuelve las operaciones en orden de registro, de la primera a la última. */
    List<RegistroAuditoria> obtenerAuditorias();
}
