package com.capitalhumano.persistencia;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.function.Supplier;

public final class BaseSQL implements AutoCloseable {
  private final Connection conexion;

  public interface Leer<T> {
    T fila(ResultSet r) throws SQLException;
  }

  BaseSQL(String url) {
  try {
    conexion = Postgres.abrir(url);

    try {
      String schema = System.getenv("CAPITAL_TEST_SCHEMA") == null
          ? "public"
          : Postgres.esquemaPrueba();

      conexion.setSchema(schema);

      transaccion(() -> {
        inicializar();
        return null;
      });

    } catch (SQLException | RuntimeException | Error e) {
      try {
        conexion.close();
      } catch (SQLException cierre) {
        e.addSuppressed(cierre);
      }
      throw e;
    }

  } catch (SQLException e) {
    throw error(e);
  }
}

  private void inicializar() {
  var relaciones = leer("""
      SELECT table_name
      FROM information_schema.tables
      WHERE table_schema = current_schema()
      """, r -> r.getString(1));

  if (relaciones.isEmpty()) {
    script("esquema.sql");
    script("inicial.sql");
    return;
  }

  if (!relaciones.containsAll(List.of(
      "ConfiguracionSistema",
      "Consultor",
      "OpcionRespuesta",
      "incluye",
      "ResultadoFactor",
      "app_item",
      "app_respuesta"
  ))) {
    throw new IllegalStateException(
        "El esquema existente es incompatible con Capital Humano. "
        + "Usá una base vacía o una con el esquema actual."
    );
  }

  boolean tieneDisparadores = leer("""
      SELECT EXISTS (
        SELECT 1 FROM information_schema.triggers
        WHERE trigger_schema = current_schema()
          AND event_object_table = 'Cuestionario'
          AND trigger_name IN (
            'registrar_avance',
            'finalizar_resultado'
          )
      )
      """, r -> r.getBoolean(1)).get(0);

  if (tieneDisparadores) {
    throw new IllegalStateException(
        "La base tiene disparadores de cuestionarios "
        + "incompatibles con los gestores. Usá una base nueva."
    );
  }
}

  private void script(String nombre) {
    try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/" + nombre))) {
      String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "");
      try (var st = conexion.createStatement()) { st.execute(sql); }
      catch (SQLException e) { throw error(e); }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static IllegalStateException error(SQLException e) {
    return new IllegalStateException("Base SQL: " + e.getMessage(), e);
  }

  private static void vincular(PreparedStatement p, Object... argumentos) throws SQLException {
    for (int i = 0; i < argumentos.length; i++) p.setObject(i + 1, argumentos[i]);
  }

  int ejecutar(String sql, Object... argumentos) {
    try (var p = conexion.prepareStatement(sql)) {
      vincular(p, argumentos);
      return p.executeUpdate();
    } catch (SQLException e) {
      throw error(e);
    }
  }

  /** El INSERT debe devolver la clave de una sola fila mediante RETURNING. */
  long insertar(String sql, Object... argumentos) {
  var ids = leer(sql, r -> r.getObject(1), argumentos);

  if (ids.size() != 1 || ids.get(0) == null) {
    throw new IllegalStateException(
        "Se esperaba un único identificador generado por la inserción."
    );
  }

  Object id = ids.get(0);

  if (!(id instanceof Number numero)) {
    throw new IllegalStateException(
        "El identificador generado no es numérico."
    );
  }

  return numero.longValue();
}

  public <T> List<T> leer(String sql, Leer<T> lector, Object... argumentos) {
    try (var p = conexion.prepareStatement(sql)) {
      vincular(p, argumentos);
      try (var r = p.executeQuery()) {
        List<T> valores = new ArrayList<>();
        while (r.next()) valores.add(lector.fila(r));
        return valores;
      }
    } catch (SQLException e) {
      throw error(e);
    }
  }

  <T> T transaccion(Supplier<T> trabajo) {
  try {
    if (!conexion.getAutoCommit()) {
      return trabajo.get();
    }

    conexion.setAutoCommit(false);
    Throwable fallo = null;

    try {
      T resultado = trabajo.get();
      conexion.commit();
      return resultado;

    } catch (RuntimeException | Error | SQLException ex) {
      fallo = ex;

      try {
        conexion.rollback();
      } catch (SQLException rollback) {
        ex.addSuppressed(rollback);

        try {
          conexion.close();
        } catch (SQLException cierre) {
          ex.addSuppressed(cierre);
        }
      }

      throw ex;

    } finally {
      try {
        if (!conexion.isClosed()) {
          conexion.setAutoCommit(true);
        }
      } catch (SQLException e) {
        if (fallo != null) {
          fallo.addSuppressed(e);
        } else {
          throw e;
        }
      }
    }

  } catch (SQLException e) {
    throw error(e);
  }
}
  
  static java.util.Date fecha(ResultSet r, String campo) throws SQLException {
    Long ms = r.getObject(campo, Long.class);
    return ms == null ? null : new java.util.Date(ms);
  }

  static Long milis(java.util.Date d) {
    return d == null ? null : d.getTime();
  }

  public void close() {
    try {
      conexion.close();
    } catch (SQLException e) {
      throw error(e);
    }
  }
}
