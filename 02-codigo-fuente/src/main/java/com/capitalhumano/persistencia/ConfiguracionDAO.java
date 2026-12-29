package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.ConfiguracionSistema;

/** Operaciones de consulta y actualización de la configuración del sistema. */
public interface ConfiguracionDAO {

    ConfiguracionSistema obtenerParametros();

    ConfiguracionSistema obtenerParametrosParaCuestionario(long idCuestionario);

    void actualizarParametros(ConfiguracionSistema configuracion);
}
