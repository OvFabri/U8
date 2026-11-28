package mx.edu.backendacademico.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import mx.edu.backendacademico.domain.Alumno;
import mx.edu.backendacademico.exception.OperacionAcademicaException;
import mx.edu.backendacademico.repository.jpa.InscripcionRepository;
import mx.edu.backendacademico.repository.jpa.MateriaEntity;
import mx.edu.backendacademico.repository.jpa.MateriaRepository;
import mx.edu.backendacademico.repository.jpa.AlumnoSpringDataRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.domain.Sort;

@SpringBootTest
@TestPropertySource(properties = "logging.level.org.hibernate.SQL=DEBUG")
@EnabledIfSystemProperty(named = "u08.postgres", matches = "true")
class InscripcionConcurrenciaPostgresTest {
    @Autowired InscripcionService servicio;
    @Autowired AlumnoService alumnos;
    @Autowired MateriaRepository materias;
    @Autowired InscripcionRepository inscripciones;
    @Autowired AlumnoSpringDataRepository alumnosJpa;

    private Long materiaId;
    private final ArrayList<Long> alumnoIds = new ArrayList<>();

    @BeforeEach
    void prepararDatos() {
        String sufijo = Long.toString(System.nanoTime());
        Alumno a = alumnos.crear("UA" + sufijo.substring(sufijo.length() - 8), "Ada Uno", "a" + sufijo + "@u.mx");
        Alumno b = alumnos.crear("UB" + sufijo.substring(sufijo.length() - 8), "Ada Dos", "b" + sufijo + "@u.mx");
        alumnoIds.add(a.id());
        alumnoIds.add(b.id());
        materiaId = materias.saveAndFlush(new MateriaEntity("T" + sufijo.substring(sufijo.length() - 8), "Materia de concurrencia", 5, 1)).getId();
    }

    @AfterEach
    void limpiarDatos() {
        if (materiaId != null) {
            inscripciones.deleteByMateriaId(materiaId);
            materias.deleteById(materiaId);
        }
        alumnoIds.forEach(id -> { if (alumnosJpa.existsById(id)) alumnos.eliminar(id); });
        alumnoIds.clear();
    }

    @Test
    void soloUnaDeDosAdmisionesConcurrentesOcupaElUnicoLugar() throws Exception {
        assertTrue(AopUtils.isAopProxy(servicio), "Debe invocarse el servicio transaccional administrado por Spring");
        var pool = Executors.newFixedThreadPool(2);
        var listos = new CountDownLatch(2);
        var iniciar = new CountDownLatch(1);
        try {
            var futuros = alumnoIds.stream().map(id -> pool.submit(() -> {
                listos.countDown();
                if (!iniciar.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("No se liberó la barrera");
                try {
                    servicio.inscribir(id, materiaId);
                    return "INSCRITA";
                } catch (OperacionAcademicaException ex) {
                    if ("SIN_CUPO".equals(ex.getCodigo())) return "SIN_CUPO";
                    throw ex;
                }
            })).toList();
            assertTrue(listos.await(10, TimeUnit.SECONDS), "Las dos tareas deben estar listas antes de competir");
            iniciar.countDown();
            var resultados = new ArrayList<String>();
            for (var futuro : futuros) resultados.add(futuro.get(20, TimeUnit.SECONDS));
            assertEquals(1, resultados.stream().filter("INSCRITA"::equals).count());
            assertEquals(1, resultados.stream().filter("SIN_CUPO"::equals).count());
            assertEquals(1, inscripciones.countByMateriaId(materiaId));
        } finally {
            iniciar.countDown();
            pool.shutdownNow();
        }
    }
}
