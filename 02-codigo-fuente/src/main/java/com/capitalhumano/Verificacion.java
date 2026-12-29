package com.capitalhumano;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.ui.*;
import java.util.*;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;

/** Recorre los dos modos en una sesión independiente mediante Launcher --verificar. */
public final class Verificacion {
  final Aplicacion a;

  public Verificacion(Aplicacion a) {
    this.a = a;
  }

  void exigir(boolean ok, String detalle) {
    if (!ok) throw new AssertionError(detalle);
  }

  static List<Node> nodos(Node n) {
    var r = new ArrayList<Node>();
    r.add(n);
    if (n instanceof Parent p) for (Node hijo : p.getChildrenUnmodifiable()) r.addAll(nodos(hijo));
    return r;
  }

  <T> List<T> controles(Class<T> tipo) {
    return nodos(a.cuerpo).stream().filter(tipo::isInstance).map(tipo::cast).toList();
  }

  void pulsar(String nombre) {
    var nodes = nodos(a.cuerpo);
    if (a.marco.getBottom() != null) nodes.addAll(nodos(a.marco.getBottom()));
    var b =
        nodes.stream()
            .filter(Button.class::isInstance)
            .map(Button.class::cast)
            .filter(x -> nombre.equals(x.getText()))
            .findFirst()
            .orElseThrow();
    exigir(!b.isDisabled(), nombre);
    b.fire();
  }

  public void ejecutar() {
    pulsar("Modo Consultor");
    pulsar("Gestionar preguntas");
    controles(TextField.class).get(2).setText("Cooperación");
    pulsar("Buscar");
    exigir(controles(TableView.class).get(0).getItems().size() == 2, "CU020");
    pulsar("Nuevo");
    pulsar("Guardar");
    exigir(a.error.isVisible(), "Validación CU021");
    var combos = controles(ComboBox.class);
    for (var c : combos) c.getSelectionModel().select(0);
    controles(TextField.class).get(0).setText("Prueba de selección");
    controles(TextArea.class).get(0).setText("¿Cómo gestionarías el encuentro?");
    pulsar("Guardar");
    a.comprobarAviso("Pregunta guardada");
    var prueba = a.sesion.preguntas.buscarPregunta(null, null, "Prueba de selección");
    exigir(prueba.size() == 1, "Alta real");
    a.sesion.preguntas.darDeBajaPregunta(prueba.get(0));
    exigir(
        a.sesion.preguntas.buscarPregunta(null, null, "Prueba de selección").isEmpty(),
        "Baja lógica");
    a.menu();
    pulsar("Evaluar candidatos");
    pulsar("Buscar");
    var resultados = controles(TableView.class).get(0);
    exigir(resultados.getItems().size() == 4, "Búsqueda CU025");
    a.marco.applyCss();
    a.marco.layout();
    var casillas =
        resultados.lookupAll(".check-box").stream()
            .filter(CheckBox.class::isInstance)
            .map(CheckBox.class::cast)
            .filter(b -> b.getGraphic() == null && !b.isDisabled())
            .toList();
    var casilla = casillas.stream().filter(b -> b.isVisible()).findFirst().orElseThrow();
    casilla.fire();
    pulsar("Agregar");
    pulsar("Siguiente");
    controles(ComboBox.class).get(0).getSelectionModel().select(0);
    pulsar("Siguiente");
    var claves = controles(TableView.class).get(0).getItems();
    var dto = (CandidatoDTO) claves.get(0);
    pulsar("Finalizar");
    a.comprobarAviso("Evaluación guardada");
    var q = a.sesion.cuestionarios.porClave(dto.getClaveAcceso());
    exigir(q.getEstado() == EstadoCuestionario.ACTIVO, "Guardado CU025");
    a.modos();
    pulsar("Modo Candidato");
    var camposLogin = controles(TextField.class);
    exigir(camposLogin.size() == 2, "El ingreso debe pedir solamente DNI y clave");
    camposLogin.get(1).setText(dto.getClaveAcceso());
    pulsar("Ingresar");
    exigir(a.error.isVisible(), "Debe solicitar el DNI cuando está vacío");
    camposLogin.get(0).setText(dto.getNroDocumento() + "0");
    pulsar("Ingresar");
    exigir(a.error.isVisible(), "Debe rechazar un DNI que no corresponde a la clave");
    camposLogin.get(0).setText(dto.getNroDocumento());
    pulsar("Ingresar");
    pulsar("Aceptar");
    pulsar("Siguiente");
    q = a.sesion.cuestionarios.porClave(dto.getClaveAcceso());
    exigir(q.getEstado() == EstadoCuestionario.EN_CURSO && q.getPosicion() == 0 && a.error.isVisible(), "Bloque incompleto");
    int totalItems = q.getBloques().stream().mapToInt(b -> b.getPreguntas().size()).sum();
    while (q.getPosicion() < totalItems) {
      Set<ToggleGroup> grupos = new HashSet<>();
      for (var b : controles(RadioButton.class)) if (grupos.add(b.getToggleGroup())) b.fire();
      if (q.getPosicion() + q.getCantidadPreguntasPorBloque() >= totalItems) {
        pulsar("Finalizar");
        a.comprobarAviso("Cuestionario completado con éxito.");
      } else pulsar("Siguiente");
      var actualizado = a.sesion.cuestionarios.porClave(dto.getClaveAcceso());
      exigir(actualizado.getPosicion() > q.getPosicion(), "El bloque no avanzó en la base");
      q = actualizado;
    }
    exigir(q.getEstado() == EstadoCuestionario.COMPLETADO && a.sesion.reportes.superaMinimos(q), "Resultado CU026");
    exigir(
        a.sesion.candidatos.validarCandidatos(List.<CandidatoDTO>of(dto)).isEmpty(),
        "El candidato completado queda libre");
    pulsar("Modo Consultor");
    pulsar("Emitir orden de mérito");
    controles(TextField.class).get(0).setText("PST-001");
    pulsar("Buscar");
    controles(TableView.class).get(0).getSelectionModel().select(0);
    pulsar("Emitir orden");
    pulsar("Aceptar");
    var ranking = controles(TableView.class).get(0).getItems();
    exigir(ranking.size() == 1 && q.getId().equals(((Cuestionario) ranking.get(0)).getId()), "Ranking CU028");
  }
}
