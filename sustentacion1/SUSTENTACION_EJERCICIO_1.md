# Documentación y Sustentación - Ejercicio 1: Paralelismo de Tareas (Fork/Join)

Este documento sirve como guía completa de estudio y sustentación para el **Ejercicio 1: Suma de Recíprocos en Paralelo** del curso de **Computación Paralela y Distribuida** (Universidad Nacional de Colombia).

---

## 1. Contexto y Objetivos del Ejercicio

El objetivo de este taller es aplicar el **framework Fork/Join de Java** (`java.util.concurrent.RecursiveAction` y `ForkJoinPool`) para paralelizar el cálculo de la suma de los recíprocos de un arreglo de números reales:

$$\text{sum} = \sum_{i=0}^{n-1} \frac{1}{\text{input}[i]}$$

### Archivo principal de trabajo:
* [ReciprocalArraySum.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion1/ejercicio_1/src/main/java/co/edu/unal/paralela/ReciprocalArraySum.java)
* Pruebas unitarias: [ReciprocalArraySumTest.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion1/ejercicio_1/src/test/java/co/edu/unal/paralela/ReciprocalArraySumTest.java)

---

## 2. Métodos y Clases a Implementar y Análisis Detallado

### Clase Interna: `ReciprocalArraySumTask` (extiende `RecursiveAction`)

#### Propósito:
Representar una tarea independiente que calcula la suma de los recíprocos de un subrango `[startIndexInclusive, endIndexExclusive)` del arreglo `input`, almacenando el resultado parcial en el atributo `value`.

#### Implementación esperada en `compute()`:
```java
@Override
protected void compute() {
    double sum = 0;
    for (int i = startIndexInclusive; i < endIndexExclusive; i++) {
        sum += 1 / input[i];
    }
    this.value = sum;
}
```

#### Explicación para la sustentación:
* **`RecursiveAction` vs `RecursiveTask<V>`:** Se usa `RecursiveAction` porque `compute()` no retorna un valor directamente (`void`); en su lugar, cada tarea guarda su resultado parcial en el campo `value` y se consulta mediante `getValue()` después de hacer `join()`.
* **Sin sincronización ni bloqueos:** Cada tarea lee un segmento disjunto de `input` y escribe únicamente en su propio campo `value`, por lo que no hay condiciones de carrera (*race conditions*) ni contención de memoria.

---

### Método 1: `parArraySum(final double[] input)`

#### Propósito:
Calcular la suma de recíprocos dividiendo el arreglo en **2 mitades iguales** ejecutadas en paralelo mediante el framework Fork/Join.

#### Implementación esperada:
```java
protected static double parArraySum(final double[] input) {
    assert input.length % 2 == 0;

    int mid = input.length / 2;
    ReciprocalArraySumTask left = new ReciprocalArraySumTask(0, mid, input);
    ReciprocalArraySumTask right = new ReciprocalArraySumTask(mid, input.length, input);

    left.fork();
    right.compute();
    left.join();

    return left.getValue() + right.getValue();
}
```

#### Explicación paso a paso para la sustentación:
1. **`left.fork()`**: Envía la tarea `left` (primera mitad `[0, mid)`) de forma asíncrona al `ForkJoinPool` para que otro hilo trabajador la ejecute.
2. **`right.compute()`**: Ejecuta la segunda mitad `[mid, input.length)` directamente en el hilo actual, evitando crear una tarea ociosa y reduciendo el overhead de planificación (*scheduling overhead*).
3. **`left.join()`**: Bloquea el hilo actual hasta que `left` termine su ejecución.
4. **Reducción final**: Suma `left.getValue() + right.getValue()`.
5. **Speedup esperado en pruebas:** Al usar 2 tareas en paralelo, [ReciprocalArraySumTest.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion1/ejercicio_1/src/test/java/co/edu/unal/paralela/ReciprocalArraySumTest.java) exige un speedup mínimo de **1.5x** sobre `seqArraySum`.

---

### Método 2: `parManyTaskArraySum(final double[] input, final int numTasks)`

#### Propósito:
Generalizar `parArraySum` para dividir el arreglo en `numTasks` secciones (*chunks*) y ejecutarlas en paralelo usando `ForkJoinTask.invokeAll(...)` o `fork()`/`join()`.

#### Implementación esperada:
```java
protected static double parManyTaskArraySum(final double[] input, final int numTasks) {
    ReciprocalArraySumTask[] tasks = new ReciprocalArraySumTask[numTasks];

    for (int i = 0; i < numTasks; i++) {
        int start = getChunkStartInclusive(i, numTasks, input.length);
        int end = getChunkEndExclusive(i, numTasks, input.length);
        tasks[i] = new ReciprocalArraySumTask(start, end, input);
    }

    ForkJoinTask.invokeAll(tasks);

    double sum = 0;
    for (int i = 0; i < numTasks; i++) {
        sum += tasks[i].getValue();
    }
    return sum;
}
```

#### Explicación paso a paso para la sustentación:
1. **Particionamiento con `getChunkStartInclusive` y `getChunkEndExclusive`**:
   * Usan `getChunkSize(nChunks, nElements) = (nElements + nChunks - 1) / nChunks` (división techo entera) para repartir los elementos de manera balanceada incluso cuando `input.length` no es divisible exactamente por `numTasks`.
   * `getChunkEndExclusive` acota el límite superior a `nElements` para evitar `ArrayIndexOutOfBoundsException` en el último chunk.
2. **`ForkJoinTask.invokeAll(tasks)`**:
   * Despacha todas las tareas en el `ForkJoinPool.commonPool()`, ejecuta una en el hilo actual y espera a que todas finalicen antes de continuar.
3. **Speedup esperado en pruebas:** Dependiendo del número de núcleos de la máquina, los tests (`testParManyTaskTwoMillion` y `testParManyTaskTwoHundredMillion`) verifican que el speedup escale acorde al paralelismo disponible.

---

## 3. Preguntas Típicas de Sustentación

1. **¿Por qué en `parArraySum` se hace `left.fork(); right.compute(); left.join();` en lugar de `left.fork(); right.fork(); left.join(); right.join();`?**
   * Porque si el hilo actual hace `fork()` de ambas tareas y luego espera, queda bloqueado sin hacer trabajo útil. Ejecutar `right.compute()` en el hilo actual aprovecha ese hilo y ahorra el costo de encolar y robar (*work-stealing*) una tarea extra.

2. **¿Por qué no hacer `left.fork(); left.join(); right.compute();`?**
   * Porque hacer `join()` inmediatamente después de `fork()` convierte la ejecución en **secuencial**: el hilo espera a que `left` termine antes de empezar `right`, anulando el paralelismo.

3. **¿Cómo funciona el `ForkJoinPool` por debajo?**
   * Utiliza un pool de hilos trabajadores (*worker threads*, por defecto igual al número de procesadores lógicos) con algoritmo **Work-Stealing**: cada hilo tiene su propia cola doble (*deque*) de tareas; si un hilo termina las suyas, "roba" tareas de la cola de otro hilo ocupado para mantener la carga balanceada.

4. **¿Por qué el speedup no es exactamente igual al número de núcleos ($N$)?**
   * Por la **Ley de Amdahl** (hay partes secuenciales como la creación de tareas y la suma final), el *overhead* de creación/planificación de tareas en el `ForkJoinPool`, y el **ancho de banda de memoria** (la suma de recíprocos es una operación *memory-bound*: lee muchos `double` de RAM haciendo pocos cálculos por elemento).

---

## 4. Cómo Compilar y Ejecutar las Pruebas

Desde la carpeta `sustentacion1\ejercicio_1`:
```powershell
mvn test
```
O manualmente sin Maven:
```powershell
mkdir out -Force | Out-Null
javac -cp "pcdp-core-0.0.4-SNAPSHOT.jar;junit-4.12.jar;hamcrest-core-1.3.jar" -d out (Get-ChildItem -Recurse src -Filter *.java | ForEach-Object FullName)
java -cp "out;pcdp-core-0.0.4-SNAPSHOT.jar;junit-4.12.jar;hamcrest-core-1.3.jar" org.junit.runner.JUnitCore co.edu.unal.paralela.ReciprocalArraySumTest
```
