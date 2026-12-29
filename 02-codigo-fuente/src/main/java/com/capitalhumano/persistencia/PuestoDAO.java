package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Puesto;
import java.util.List;

/** Operaciones de persistencia y consulta de puestos. */
public interface PuestoDAO {

    void crearPuesto(Puesto puesto);

    void modificarPuesto(Puesto puesto);

    void eliminarPuesto(String codigo);

    List<Puesto> buscarPuestos(String codigo, String nombre, String empresa);

    Puesto obtenerPuesto(String codigo);
}
