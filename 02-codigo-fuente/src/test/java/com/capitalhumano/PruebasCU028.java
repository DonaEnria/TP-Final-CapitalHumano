package com.capitalhumano;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.gestor.*;
import com.capitalhumano.persistencia.*;
import com.capitalhumano.servicio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;

/** Pruebas ejecutables del flujo de búsqueda y emisión de orden de mérito del CU028. */
public final class PruebasCU028 {
    private static BaseSQL base;
    private static PuestoDAO puestoDAO;
    private static EvaluacionDAO evaluacionDAO;
    private static int ejecutadas;
    private static int fallidas;

    private PruebasCU028() { }

    public static void main(String[] args) {
        CatalogoPruebas.ejecutar(PruebasCU028::ejecutarPruebas);
    }

    private static void ejecutarPruebas(BaseSQL db) {
        base = db;
        puestoDAO = new PuestoDAOSQL(db);
        evaluacionDAO = new EvaluacionDAOSQL(db, puestoDAO);
        var puesto = puesto("P-1", "Analista", new Empresa("Acme"), true);
        var otro = puesto("P-2", "Tester", new Empresa("Beta"), true);
        for (var seleccionado : List.of(puesto, otro, puesto)) {
            evaluacionDAO.guardar(new Evaluacion(null, new Date(1_700_000_000_000L), seleccionado));
        }
        probar("el DAO recupera puesto y requisitos desde PostgreSQL", PruebasCU028::leerEvaluacion);
        probar("el alta y la eliminación respetan las claves de la base", PruebasCU028::altaYEliminacion);
        probar("buscar puesto filtra por código, nombre y empresa ignorando mayúsculas", PruebasCU028::buscarPuestos);
        probar("buscar puesto excluye puestos inactivos", PruebasCU028::buscarPuestosActivos);
        probar("obtener puesto devuelve el puesto por código", PruebasCU028::obtenerPuesto);
        probar("obtener puesto rechaza código vacío", PruebasCU028::obtenerPuestoCodigoVacio);
        probar("conteos distinguen candidatos y cuestionarios completados", PruebasCU028::conteos);
        probar("listar evaluaciones devuelve DTOs del puesto correcto", PruebasCU028::listarEvaluaciones);
        probar("buscar cuestionarios filtra por ids de evaluación", PruebasCU028::buscarCuestionariosPorEvaluaciones);
        probar("orden de mérito prioriza aptos, puntaje y agrupa los demás por estado", PruebasCU028::emitirOrdenMerito);
        probar("orden de mérito rechaza selección de evaluaciones vacía", PruebasCU028::ordenSinEvaluaciones);
        probar("CSV exporta filas con cabecera, estado y datos escapados", PruebasCU028::exportarCSV);
        probar("PuestoDTO conserva ambos conteos", PruebasCU028::puestoDTOConConteos);

        System.out.println("Pruebas CU028 ejecutadas: " + ejecutadas + "; fallidas: " + fallidas + ".");
        if (fallidas > 0) throw new AssertionError("Fallaron " + fallidas + " pruebas del CU028.");
    }

    private static void leerEvaluacion() {
        var evaluaciones = CatalogoPruebas.evaluacionesConCuestionarios(base, evaluacionDAO, " P-1 ");
        igual(2, evaluaciones.size());
        var primera = evaluaciones.get(0);
        igual(new Date(1_700_000_000_000L), primera.getFecha());
        igual("Acme", primera.getPuesto().getEmpresa().getNombre());
        var requisito = primera.getPuesto().getCompetenciasRequeridas().get(0);
        igual(10L, requisito.getCompetencia().getId());
        igual(5.0, requisito.getPuntajeMinimo());
        primera.getPuesto().setActivo(false);
        igual(true, CatalogoPruebas.evaluacionesConCuestionarios(base, evaluacionDAO, "P-1").get(0).getPuesto().getActivo());
        igual(0, evaluacionDAO.obtenerEvaluacionesPorPuesto("P-inexistente").size());
        igual(0, CatalogoPruebas.evaluacionesConCuestionarios(base, evaluacionDAO, "P-inexistente").size());
        espera(IllegalArgumentException.class, () -> evaluacionDAO.obtenerEvaluacionesPorPuesto(" "));
    }

    private static void altaYEliminacion() {
        var puesto = puesto("P-2", "Nombre local", new Empresa("Empresa local"), true);
        var evaluacion = new Evaluacion(null, new Date(), puesto);
        evaluacionDAO.guardar(evaluacion);
        verdadero(evaluacion.getId() != null);
        var leida = evaluacionDAO.obtenerEvaluacionesPorPuesto("P-2").get(1);
        igual(evaluacion.getId(), leida.getId());
        igual("Tester", leida.getNombrePuesto());
        espera(IllegalArgumentException.class, () -> evaluacionDAO.guardar(evaluacion));
        CatalogoPruebas.eliminarEvaluacion(base, evaluacion);
        espera(IllegalArgumentException.class, () -> evaluacionDAO.obtenerPorId(evaluacion.getId()));
        igual(1, evaluacionDAO.obtenerEvaluacionesPorPuesto("P-2").size());
    }

    private static void buscarPuestos() {
        var gestor = new GestorPuestos(puestoDAO);
        var resultado = gestor.buscarPuesto(" p-1 ", "NALIS", " acme ");
        igual(List.of("P-1"), resultado.stream().map(Puesto::getCodigo).toList());
        igual("Analista", resultado.getFirst().getNombre());
        igual("Acme", resultado.getFirst().getEmpresa().getNombre());
        igual(2, gestor.buscarPuesto(null, "analista", null).size());
        igual(0, gestor.buscarPuesto("P-1", "analista", "beta").size());
        igual(0, gestor.buscarPuesto("%", null, null).size());
        igual(0, gestor.buscarPuesto(null, "_", "").size());    // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
    }

    private static void buscarPuestosActivos() {
        var gestor = new GestorPuestos(puestoDAO);
        igual(List.of("P-1", "P-2"), gestor.buscarPuesto("P-", null, null).stream().map(Puesto::getCodigo).toList());
        igual(false, gestor.obtenerPuesto("P-3").getActivo());
        igual(0, gestor.buscarPuesto(null, "retirado", null).size());   // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
    }

    private static void obtenerPuesto() {
        var gestor = new GestorPuestos(puestoDAO);
        var puesto = gestor.obtenerPuesto(" P-1 ");
        igual("P-1", puesto.getCodigo());
        igual(1, puesto.getCompetenciasRequeridas().size());
        var requisito = puesto.getCompetenciasRequeridas().getFirst();
        igual("Análisis", requisito.getCompetencia().getNombre());
        igual(5.0, requisito.getPuntajeMinimo());
        puesto.setActivo(false);
        igual(true, gestor.obtenerPuesto("P-1").getActivo());
        igual(null, gestor.obtenerPuesto("P-no-existe"));
    }

    private static void obtenerPuestoCodigoVacio() {
        espera(IllegalArgumentException.class, () -> puestoDAO.obtenerPuesto("  "));
        espera(IllegalArgumentException.class, () -> puestoDAO.obtenerPuesto(null));
    }

    private static void conteos() {
        Fixture f = new Fixture();
        Candidato repetido = candidato(1, "Pérez", "Ana");
        f.agregarCuestionario(repetido, f.evaluacion1, EstadoCuestionario.COMPLETADO, 8.0, "00000001");
        f.agregarCuestionario(repetido, f.evaluacion2, EstadoCuestionario.INCOMPLETO, null, "00000002");
        f.agregarCuestionario(candidato(2, "López", "Luis"), f.evaluacion1,
                EstadoCuestionario.COMPLETADO, 6.0, "00000003");
        f.agregarCuestionario(candidato(3, "Otro", "Puesto"), f.evaluacionOtroPuesto,
                EstadoCuestionario.COMPLETADO, 9.0, "00000004");

        GestorPuestos gestor = f.gestorPuestos();
        igual(3, gestor.contarCuestionariosPorPuesto(" P-1 "));
        igual(Integer.valueOf(2), gestor.contarCandidatosPorPuesto(f.puesto.getCodigo()));
        igual(Integer.valueOf(2), gestor.contarEvaluacionesCompletasPorPuesto(f.puesto.getCodigo()));
    }

    private static void listarEvaluaciones() {
        Fixture f = new Fixture();
        List<EvaluacionDTO> resultado = new GestorReportes(evaluacionDAO, f.cuestionarioDAO,
                new ExportadorCSV()).listarEvaluacionesDelPuesto(f.puesto.getCodigo());
        igual(2, resultado.size());
        igual(f.evaluacion1.getId(), resultado.get(0).getId());
        igual(f.puesto.getNombre(), resultado.get(0).getNombrePuesto());
        List<EvaluacionDTO> delOtroPuesto = new GestorReportes(evaluacionDAO, f.cuestionarioDAO,
                new ExportadorCSV()).listarEvaluacionesDelPuesto(f.otroPuesto.getCodigo());
        igual(1, delOtroPuesto.size());
        igual(f.evaluacionOtroPuesto.getId(), delOtroPuesto.get(0).getId());
    }

    private static void buscarCuestionariosPorEvaluaciones() {
        Fixture f = new Fixture();
        Cuestionario a = f.agregarCuestionario(candidato(1, "A", "Uno"), f.evaluacion1,
                EstadoCuestionario.COMPLETADO, 8.0, "00000001");
        f.agregarCuestionario(candidato(2, "B", "Dos"), f.evaluacion2,
                EstadoCuestionario.COMPLETADO, 7.0, "00000002");
        f.agregarCuestionario(candidato(3, "C", "Tres"), f.evaluacionOtroPuesto,
                EstadoCuestionario.COMPLETADO, 9.0, "00000003");
        List<Cuestionario> resultado = f.cuestionarioDAO.buscarCuestionariosPorEvaluaciones(
                List.of(f.evaluacion1.getId()));
        igual(1, resultado.size());
        igual(a.getId(), resultado.get(0).getId());
        igual(8.0, resultado.get(0).getResultados().getFirst().getPuntajeObtenido());
        igual(2, f.cuestionarioDAO.buscarCuestionariosPorEvaluaciones(
                List.of(f.evaluacion1.getId(), f.evaluacion2.getId(), f.evaluacion1.getId())).size());
        igual(0, f.cuestionarioDAO.buscarCuestionariosPorEvaluaciones(List.of()).size());
    }

    private static void emitirOrdenMerito() {
        Fixture f = new Fixture();
        Candidato mejor = candidato(1, "Alvarez", "Ana");
        Candidato segundo = candidato(2, "Bravo", "Beto");
        Candidato noAlcanza = candidato(3, "Cruz", "Ceci");
        Candidato incompleto = candidato(4, "Díaz", "Dani");
        Candidato sinContestar = candidato(5, "Estevez", "Ema");
        f.agregarCuestionario(mejor, f.evaluacion1, EstadoCuestionario.COMPLETADO, 9.0, "00000001");
        f.agregarCuestionario(segundo, f.evaluacion1, EstadoCuestionario.COMPLETADO, 7.0, "00000002");
        f.agregarCuestionario(noAlcanza, f.evaluacion1, EstadoCuestionario.COMPLETADO, 3.0, "00000003");
        f.agregarCuestionario(incompleto, f.evaluacion1, EstadoCuestionario.INCOMPLETO, null, "00000004");
        f.agregarCuestionario(sinContestar, f.evaluacion1, EstadoCuestionario.SIN_CONTESTAR, null, "00000005");

        GestorReportes gestor = new GestorReportes(evaluacionDAO, f.cuestionarioDAO, new ExportadorCSV());
        ReporteOrdenMerito reporte = gestor.emitirOrdenMerito(f.puesto, List.of(f.evaluacion1.getId()));
        igual(f.puesto, reporte.leerPuesto());
        igual(5, reporte.leerCandidatos().size());
        igual(List.of(1, 2, 3, 4, 5), reporte.leerCandidatos().stream().map(Candidato::getNroCandidato).toList());
        verdadero(reporte.leerFechaEmision() != null);
    }

    private static void ordenSinEvaluaciones() {
        Fixture f = new Fixture();
        GestorReportes gestor = new GestorReportes(evaluacionDAO, f.cuestionarioDAO, new ExportadorCSV());
        espera(IllegalArgumentException.class, () -> gestor.emitirOrdenMerito(f.puesto, List.of()));
    }

    private static void exportarCSV() throws Exception {
        Fixture f = new Fixture();
        f.agregarCuestionario(candidato(1, "Pérez, Jr.", "Ana \"A\""), f.evaluacion1,
                EstadoCuestionario.COMPLETADO, 8.0, "00000001");
        Path archivo = Files.createTempFile("cu028-", ".csv");
        try {
            new GestorReportes(evaluacionDAO, f.cuestionarioDAO, new ExportadorCSV())
                    .exportarResultadosCSV(f.puesto, archivo.toString());
            String texto = Files.readString(archivo, StandardCharsets.UTF_8);
            verdadero(texto.contains("Tipo de documento"));
            verdadero(texto.contains("Pérez, Jr."));
            verdadero(texto.contains("Ana \"\"A\"\""));
            verdadero(texto.contains("COMPLETADO"));
            verdadero(texto.contains("Puesto"));
        } finally {
            Files.deleteIfExists(archivo);
        }
    }

    private static void puestoDTOConConteos() {
        Puesto puesto = puesto("P-1", "Analista", new Empresa("Empresa"), true);
        PuestoDTO dto = new PuestoDTO(puesto, 12, 8);
        igual(Integer.valueOf(12), dto.getCantidadCandidatos());
        igual(Integer.valueOf(8), dto.getCantidadEvaluacionesCompletas());
    }

    private static Puesto puesto(String codigo, String nombre, Empresa empresa, boolean activo) {
        return new Puesto(codigo, nombre, "Descripción", activo, empresa, List.of());
    }

    private static Candidato candidato(int nro, String apellido, String nombre) {
        return new Candidato(true, nro, apellido, nombre, "DNI", String.valueOf(30_000_000 + nro),
                new Date(0), "X", "Argentina", "Universitario", "c" + nro + "@test.local", false);
    }

    private static void probar(String nombre, Prueba prueba) {
        ejecutadas++;
        try {
            CatalogoPruebas.aislar(base, () -> {
                try {
                    prueba.ejecutar();
                } catch (Exception fallo) {
                    throw new AssertionError(fallo);
                }
            });
            System.out.println("OK: " + nombre);
        } catch (Throwable error) {
            fallidas++;
            System.err.println("FALLO: " + nombre + " -> " + error);
        }
    }

    @FunctionalInterface
    private interface Prueba {
        void ejecutar() throws Exception;
    }

    private static void igual(Object esperado, Object actual) {
        if (esperado == null ? actual != null : !esperado.equals(actual)) {
            throw new AssertionError("Esperado: " + esperado + "; recibido: " + actual);
        }
    }

    private static void verdadero(boolean condicion) {
        if (!condicion) throw new AssertionError("Se esperaba verdadero.");
    }

    private static void espera(Class<? extends Throwable> tipo, Runnable accion) {
        try {
            accion.run();
        } catch (Throwable error) {
            if (tipo.isInstance(error)) return;
            throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " pero se recibió " + error, error);
        }
        throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " y no se lanzó ninguna excepción.");
    }

    private static final class Fixture {
        private final CuestionarioDAO cuestionarioDAO = new CuestionarioDAOSQL(
                base, new OpcionRespuestaDAOSQL(base), evaluacionDAO);
        private final List<Evaluacion> evaluaciones = CatalogoPruebas.evaluacionesConCuestionarios(base, evaluacionDAO, "P-1");
        private final Evaluacion evaluacion1 = evaluaciones.get(0);
        private final Evaluacion evaluacion2 = evaluaciones.get(1);
        private final Evaluacion evaluacionOtroPuesto = CatalogoPruebas.evaluacionesConCuestionarios(base, evaluacionDAO, "P-2").get(0);
        private final Puesto puesto = evaluacion1.getPuesto();
        private final Puesto otroPuesto = evaluacionOtroPuesto.getPuesto();

        private Cuestionario agregarCuestionario(Candidato candidato, Evaluacion evaluacion,
                                                  EstadoCuestionario estado, Double puntaje, String clave) {
            Cuestionario cuestionario = new Cuestionario(estado, clave, candidato, evaluacion);
            CatalogoPruebas.candidato(base, candidato);
            cuestionarioDAO.guardar(cuestionario);
            if (puntaje != null) CatalogoPruebas.resultado(base, cuestionario, puntaje);
            return cuestionario;
        }

        private GestorPuestos gestorPuestos() {
            return new GestorPuestos(puestoDAO, cuestionarioDAO);
        }
    }
}
