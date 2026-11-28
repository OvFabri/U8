# Unidad 08 — Transacciones y concurrencia

## Qué contiene

- `codigo/U08-inicio`: proyecto de inicio completado con el reto y las funciones de materias e inscripciones.
- `evidencia/pruebas-generales.txt`: ejecución de las pruebas habituales. Resultado: 5 ejecutadas, 0 fallidas y 1 omitida (la prueba de concurrencia requiere PostgreSQL).
- `evidencia/reto-concurrencia-postgres.txt`: ejecución dedicada del reto en PostgreSQL 17. Resultado: 1 prueba, 0 fallidas y 0 omitidas; una inscripción fue aceptada y la otra rechazada por falta de cupo.

## Explicación del reto

El servicio usa una transacción y obtiene la materia mediante `MateriaRepository.bloquearPorId`, anotada con `PESSIMISTIC_WRITE`. Hibernate envía a PostgreSQL una consulta `SELECT ... FOR NO KEY UPDATE`. Las dos tareas Java se coordinan con `CountDownLatch` para intentar la operación al mismo tiempo; la barrera solo sincroniza el inicio. El bloqueo efectivo está en PostgreSQL: la segunda transacción espera a que la primera confirme o revierta antes de revisar el cupo. Luego encuentra el asiento ocupado y devuelve `SIN_CUPO`.

La prueba invoca el bean de Spring real y comprueba que es proxy transaccional, usa una materia con cupo 1 y verifica tanto los dos resultados como el único registro persistido. Una sincronización local no bastaría: no aparecería el `FOR NO KEY UPDATE` enviado a PostgreSQL y no coordinaría otras instancias de la aplicación.

## Cómo repetir el reto

Con Java y Podman instalados, desde la carpeta `codigo/U08-inicio`:

```bash
podman start u08-postgres-lab
DB_URL=jdbc:postgresql://localhost:5433/academico ./mvnw -B -Du08.postgres=true -Dtest=InscripcionConcurrenciaPostgresTest test
```

El archivo `compose.yaml` también define PostgreSQL en el puerto 5433 para quien use Docker Compose. La prueba crea sus propios alumnos y materia de cupo 1, y los elimina al terminar. La base de laboratorio está aislada del ejercicio anterior.

## Evidencia sugerida para Teams

Sube `U08-entrega.zip` como evidencia de la tarea de la Unidad 08. Si el profesor pide capturas, puedes tomar una del resultado `BUILD SUCCESS` de la prueba PostgreSQL y otra del código `InscripcionConcurrenciaPostgresTest.java` y `MateriaRepository.java`.
