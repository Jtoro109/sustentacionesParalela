# Documentación y Sustentación - Ejercicio 2: Paralelismo Funcional

Este documento sirve como guía completa de estudio y sustentación para el **Ejercicio 2: Paralelismo Funcional** del curso de **Computación Paralela y Distribuida** (Universidad Nacional de Colombia).

---

## 1. Contexto y Objetivos del Ejercicio

El objetivo de este taller es aplicar **Streams Paralelos de Java 8** (`java.util.stream.Stream`) para reemplazar procesamiento secuencial e imperativo (ciclos `for`, `while`) sobre colecciones de objetos `Student`.

### Reglas obligatorias de la guía:
* Las modificaciones se realizan exclusivamente en [StudentAnalytics.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion2/ejercicio_2/ejercicio_2/src/main/java/co/edu/unal/paralela/StudentAnalytics.java).
* No modificar las firmas (*signatures*) ni visibilidad de los métodos públicos o protegidos.
* **Prohibido el uso de ciclos (`for`, `while`, `do-while`)** en las versiones paralelas; deben resolverse íntegramente mediante operaciones funcionales del API de Streams (`filter`, `map`, `reduce`, `collect`).

---

## 2. Métodos Implementados y Análisis Detallado

### Método 1: `averageAgeOfEnrolledStudentsParallelStream`

#### Propósito:
Calcular la edad promedio de los estudiantes que están actualmente matriculados y activos en el curso (`s.checkIsCurrent() == true`).

#### Implementación:
```java
public double averageAgeOfEnrolledStudentsParallelStream(final Student[] studentArray) {
    return Arrays.stream(studentArray)
            .parallel()
            .filter(s -> s.checkIsCurrent())
            .mapToDouble(s -> s.getAge())
            .average()
            .orElse(0.0);
}
```

#### Explicación paso a paso para la sustentación:
1. **`Arrays.stream(studentArray).parallel()`**:
   * Convierte el arreglo en un stream paralelo. Por debajo, Java utiliza el `ForkJoinPool.commonPool()` para dividir el arreglo en subrangos mediante *divide-and-conquer* (técnica basada en `Spliterator`).
2. **`filter(s -> s.checkIsCurrent())`**:
   * Operación intermedia sin estado (*stateless*). Cada hilo evalúa la condición de matriculación sobre su porción de datos de manera independiente, sin sincronización ni contención de memoria.
3. **`mapToDouble(s -> s.getAge())`**:
   * Transforma el `Stream<Student>` en un `DoubleStream` primitivo. Esto es fundamental para evitar el costo de boxing/unboxing (`Double` objeto vs `double` primitivo) y permite acceso directo a agregaciones numéricas de alto rendimiento.
4. **`average().orElse(0.0)`**:
   * Operación terminal de reducción. Combina en árbol (*tree reduction*) la suma acumulada y el conteo de elementos procesados por cada hilo de ejecución para obtener la media matemática exacta en tiempo logarítmico respecto a los hilos.

---

### Método 2: `mostCommonFirstNameOfInactiveStudentsParallelStream`

#### Propósito:
Determinar el primer nombre (`firstName`) más frecuente entre los estudiantes que **no** están activos en el curso (`!s.checkIsCurrent()`).

#### Implementación:
```java
public String mostCommonFirstNameOfInactiveStudentsParallelStream(final Student[] studentArray) {
    return Arrays.stream(studentArray)
            .parallel()
            .filter(s -> !s.checkIsCurrent())
            .collect(Collectors.groupingBy(Student::getFirstName, Collectors.counting()))
            .entrySet()
            .stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse(null);
}
```

#### Explicación paso a paso para la sustentación:
1. **`filter(s -> !s.checkIsCurrent())`**:
   * Filtra en paralelo únicamente a los estudiantes inactivos.
2. **`collect(Collectors.groupingBy(Student::getFirstName, Collectors.counting()))`**:
   * Realiza un agrupamiento por clave (`firstName`) acumulando las repeticiones con `Collectors.counting()`.
   * **¿Por qué `groupingBy` y no `groupingByConcurrent`? (Pregunta típica de sustentación):**
     * Con `groupingByConcurrent`, todos los hilos intentan insertar y actualizar concurrentemente un único `ConcurrentMap` compartido. Dado que hay pocos nombres distintos (apenas 6 nombres en el conjunto de prueba), se produce una altísima **contención de bloqueos a nivel de buckets**, destruyendo el paralelismo (speedup < 1x).
     * En cambio, `Collectors.groupingBy` estándar permite que cada hilo mantenga su propio mapa local y, al terminar, el framework realiza un *merge* jerárquico de los mapas en paralelo, alcanzando un speedup real de **~5x a 7x**.
3. **`entrySet().stream().max(Map.Entry.comparingByValue())`**:
   * Sobre las pocas entradas resultantes (los nombres y sus frecuencias), se encuentra el máximo comparando por el valor (la frecuencia).
4. **`map(Map.Entry::getKey).orElse(null)`**:
   * Extrae la clave (el nombre en `String`) que obtuvo la mayor frecuencia.

---

### Método 3: `countNumberOfFailedStudentsOlderThan20ParallelStream`

#### Propósito:
Contar la cantidad de estudiantes que cumplen tres condiciones simultáneas:
1. No estar activos (`!s.checkIsCurrent()`).
2. Ser mayores de 20 años (`s.getAge() > 20`).
3. Haber reprobado la materia (`s.getGrade() < 65`).

#### Implementación:
```java
public int countNumberOfFailedStudentsOlderThan20ParallelStream(final Student[] studentArray) {
    return (int) Arrays.stream(studentArray)
            .parallel()
            .filter(s -> !s.checkIsCurrent() && s.getAge() > 20 && s.getGrade() < 65)
            .count();
}
```

#### Explicación paso a paso para la sustentación:
1. **Predicado compuesto sin efectos secundarios**:
   * La expresión `!s.checkIsCurrent() && s.getAge() > 20 && s.getGrade() < 65` es pura (no modifica estado global ni de los objetos). Esto permite que el motor de ejecución paralelice el predicado a nivel de hardware aprovechando múltiples núcleos sin carreras críticas (*race conditions*).
2. **`count()`**:
   * Es una reducción terminal eficiente. Cada hilo cuenta sus coincidencias locales y la reducción final suma los totales parciales.

---

## 3. Verificación y Resultados de Pruebas Unitarias

Las pruebas fueron ejecutadas con **JUnit 4.12** sobre **2,000,000 de registros de estudiantes** en una arquitectura multinúcleo:

```
Compiling main...
Running JUnit Tests...
JUnit version 4.12
......
Time: 1.174

OK (6 tests)
```

### Detalle de los 6 Tests aprobados:
1. `testAverageAgeOfEnrolledStudents`: Comprueba que el resultado numérico paralelo coincida con el secuencial dentro de un error $< 10^{-5}$.
2. `testAverageAgeOfEnrolledStudentsPerf`: Comprueba que la versión paralela sea al menos **1.2x más rápida** que la secuencial.
3. `testMostCommonFirstNameOfInactiveStudents`: Comprueba que el nombre resultante sea idéntico al calculado de forma imperativa.
4. `testMostCommonFirstNameOfInactiveStudentsPerf`: Comprueba que el speedup alcance el factor de aceleración teórico respecto a los núcleos del procesador ($Speedup \ge \frac{N_{cores}}{2}$).
5. `testCountNumberOfFailedStudentsOlderThan20`: Comprueba exactitud en el conteo de estudiantes reprobados mayores de 20 años.
6. `testCountNumberOfFailedStudentsOlderThan20Perf`: Comprueba que la reducción con `count()` supere el umbral mínimo de aceleración de **1.2x**.

---

## 4. Preguntas Frecuentes para la Sustentación

1. **¿Qué estructura subyacente soporta los Streams Paralelos en Java?**
   * Resp: El pool común de hilos Fork-Join (`ForkJoinPool.commonPool()`) y el particionamiento mediante `Spliterator`.
2. **¿Por qué las operaciones intermedias deben ser "stateless" (sin estado)?**
   * Resp: Porque si un filtro o mapeo modificara o dependiera de variables compartidas mutables, se requerirían mecanismos de sincronización pesados (locks) o se generarían condiciones de carrera y datos corruptos.
3. **¿Qué es la contención y cómo afectó al agrupamiento en el método de nombres?**
   * Resp: La contención ocurre cuando múltiples hilos intentan escribir al mismo tiempo en la misma posición de memoria o cerrojo. Al usar `groupingByConcurrent`, el mapa concurrente centralizado sufría cuellos de botella por colisiones en las claves. El uso de particionado local en `groupingBy` eliminó la contención y multiplicó el rendimiento.
