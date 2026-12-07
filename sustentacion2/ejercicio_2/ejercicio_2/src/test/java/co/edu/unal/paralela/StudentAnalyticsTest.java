package co.edu.unal.paralela;

import java.util.Random;

import junit.framework.TestCase;

public class StudentAnalyticsTest extends TestCase {
    // Cantidad de ejecuciones usada para medir el rendimiento de cada implementación.
    final static int REPEATS = 10;

    // Valores posibles que se asignan aleatoriamente a los estudiantes de prueba.
    private final static String[] firstNames = {"Sanjay", "Yunming", "John", "Vivek", "Shams", "Max"};
    private final static String[] lastNames = {"Chatterjee", "Zhang", "Smith", "Sarkar", "Imam", "Grossman"};

    // Consulta cuántos procesadores lógicos tiene disponibles la máquina.
    private static int getNCores() {
            return Runtime.getRuntime().availableProcessors();
    }

    /*
     * Crea un conjunto grande y reproducible de estudiantes para usarlo en las pruebas.
     * Los primeros 600 000 se marcan como estudiantes actuales; el resto, como inactivos.
     */
    private Student[] generateStudentData() {
        final int N_STUDENTS = 2000000;
        final int N_CURRENT_STUDENTS = 600000;

        // El arreglo reserva espacio para todos los estudiantes que se generarán.
        Student[] students = new Student[N_STUDENTS];
        // La semilla fija hace que las pruebas generen los mismos datos en cada ejecución.
        Random r = new Random(123);

        // Asigna a cada estudiante nombres, edad, calificación y estado aleatorios.
        for (int s = 0; s < N_STUDENTS; s++) {
            final String firstName = firstNames[r.nextInt(firstNames.length)];
            final String lastName = lastNames[r.nextInt(lastNames.length)];
            final double age = r.nextDouble() * 100.0;
            final int grade = 1 + r.nextInt(100);
            final boolean current = (s < N_CURRENT_STUDENTS);

            students[s] = new Student(firstName, lastName, age, grade, current);
        }

        return students;
    }

    /*
     * Compara la edad promedio obtenida por la versión paralela con la versión imperativa,
     * y calcula cuántas veces más rápida es la versión paralela.
     */
    private double averageAgeOfEnrolledStudentsHelper(final int repeats) {
        // Prepara los datos y el objeto que contiene los métodos de análisis.
        final Student[] students = generateStudentData();
        final StudentAnalytics analytics = new StudentAnalytics();

        // Usa la versión imperativa como resultado de referencia para validar la paralela.
        final double ref = analytics.averageAgeOfEnrolledStudentsImperative(students);

        // Mide el tiempo total de varias ejecuciones secuenciales.
        final long startSequential = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.averageAgeOfEnrolledStudentsImperative(students);
        }
        final long endSequential = System.currentTimeMillis();

        // Calcula el promedio en paralelo y verifica que coincida con el resultado de referencia.
        final double calc = analytics.averageAgeOfEnrolledStudentsParallelStream(students);
        final double err = Math.abs(calc - ref);
        final String msg = "Expected " + ref + " but found " + calc + ", err = " + err;
        assertTrue(msg, err < 1E-5);

        // Mide el tiempo total de varias ejecuciones paralelas.
        final long startParallel = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.averageAgeOfEnrolledStudentsParallelStream(students);
        }
        final long endParallel = System.currentTimeMillis();

        // El speedup es el tiempo secuencial dividido por el tiempo paralelo.
        return (double)(endSequential - startSequential) / (double)(endParallel - startParallel);
    }

    /*
     * Comprueba que el promedio calculado por averageAgeOfEnrolledStudentsParallelStream
     * coincida con el promedio de la versión imperativa.
     */
    public void testAverageAgeOfEnrolledStudents() {
        // Una repetición basta para verificar la exactitud del resultado.
        averageAgeOfEnrolledStudentsHelper(1);
    }

    /*
     * Comprueba el rendimiento de averageAgeOfEnrolledStudentsParallelStream frente
     * a la implementación imperativa.
     */
    public void testAverageAgeOfEnrolledStudentsPerf() {
        // Consulta los núcleos disponibles; el umbral de esta prueba es fijo.
        final int ncores = getNCores();
        // Mide el speedup ejecutando ambas implementaciones varias veces.
        final double speedup = averageAgeOfEnrolledStudentsHelper(REPEATS);
        String msg = "Expected parallel version to run at least 1.2x faster but speedup was " + speedup;
        // La prueba falla si la versión paralela no supera el umbral esperado de 1.2x.
        assertTrue(msg, speedup > 1.2);
    }

    /*
     * Compara el nombre más común entre los estudiantes inactivos y mide el speedup
     * de la versión paralela respecto a la versión imperativa.
     */
    private double mostCommonFirstNameOfInactiveStudentsHelper(final int repeats) {
        // Prepara los datos de entrada y el objeto de análisis.
        final Student[] students = generateStudentData();
        final StudentAnalytics analytics = new StudentAnalytics();

        // Obtiene el resultado secuencial que servirá como referencia.
        final String ref = analytics.mostCommonFirstNameOfInactiveStudentsImperative(students);

        // Mide varias ejecuciones de la implementación secuencial.
        final long startSequential = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.mostCommonFirstNameOfInactiveStudentsImperative(students);
        }
        final long endSequential = System.currentTimeMillis();

        // Calcula el resultado paralelo y comprueba que sea igual al de referencia.
        final String calc = analytics.mostCommonFirstNameOfInactiveStudentsParallelStream(students);
        assertEquals("Mismatch in calculated values", ref, calc);

        // Mide varias ejecuciones de la implementación paralela.
        final long startParallel = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.mostCommonFirstNameOfInactiveStudentsParallelStream(students);
        }
        final long endParallel = System.currentTimeMillis();

        // Retorna la razón entre el tiempo secuencial y el paralelo.
        return (double)(endSequential - startSequential) / (double)(endParallel - startParallel);
    }

    /*
     * Comprueba que mostCommonFirstNameOfInactiveStudentsParallelStream encuentre
     * el mismo nombre más frecuente que la versión imperativa.
     */
    public void testMostCommonFirstNameOfInactiveStudents() {
        // Ejecuta una vez la comparación de resultados, sin enfocarse en el rendimiento.
        mostCommonFirstNameOfInactiveStudentsHelper(1);
    }

    /*
     * Comprueba el speedup de mostCommonFirstNameOfInactiveStudentsParallelStream
     * con respecto a la versión imperativa.
     */
    public void testMostCommonFirstNameOfInactiveStudentsPerf() {
        // Define como objetivo la mitad del número de núcleos disponibles.
        final int ncores = getNCores();
        final double speedup = mostCommonFirstNameOfInactiveStudentsHelper(REPEATS);
        final double expectedSpeedup = (double)ncores * 0.5;
        String msg = "Expected speedup to be at least " + expectedSpeedup + " but was " + speedup;
        // Falla si el speedup medido no alcanza el objetivo calculado.
        assertTrue(msg, speedup >= expectedSpeedup);

    }

    /*
     * Compara el conteo de estudiantes inactivos, mayores de 20 años y con nota menor
     * que 65; además, mide el speedup de la versión paralela.
     */
    private double countNumberOfFailedStudentsOlderThan20Helper(final int repeats) {
        // Prepara los datos de entrada y el objeto de análisis.
        final Student[] students = generateStudentData();
        final StudentAnalytics analytics = new StudentAnalytics();

        // Usa el conteo imperativo como resultado de referencia.
        final int ref = analytics.countNumberOfFailedStudentsOlderThan20Imperative(students);

        // Mide varias ejecuciones de la implementación secuencial.
        final long startSequential = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.countNumberOfFailedStudentsOlderThan20Imperative(students);
        }
        final long endSequential = System.currentTimeMillis();

        // Calcula el conteo paralelo y verifica que coincida con el valor de referencia.
        final int calc = analytics.countNumberOfFailedStudentsOlderThan20ParallelStream(students);
        assertEquals("Mismatch in calculated values", ref, calc);

        // Mide varias ejecuciones de la implementación paralela.
        final long startParallel = System.currentTimeMillis();
        for (int r = 0; r < repeats; r++) {
            analytics.countNumberOfFailedStudentsOlderThan20ParallelStream(students);
        }
        final long endParallel = System.currentTimeMillis();

        // Retorna la razón entre el tiempo secuencial y el paralelo.
        return (double)(endSequential - startSequential) / (double)(endParallel - startParallel);
    }

    /*
     * Comprueba que countNumberOfFailedStudentsOlderThan20ParallelStream cuente
     * los mismos estudiantes que la versión imperativa.
     */
    public void testCountNumberOfFailedStudentsOlderThan20() {
        // Ejecuta una vez la comparación de resultados.
        countNumberOfFailedStudentsOlderThan20Helper(1);
    }

    /*
     * Comprueba el rendimiento de countNumberOfFailedStudentsOlderThan20ParallelStream
     * frente a la implementación imperativa.
     */
    public void testCountNumberOfFailedStudentsOlderThan20Perf() {
        // Consulta los núcleos disponibles; el umbral de esta prueba es fijo.
        final int ncores = getNCores();
        // Mide el speedup ejecutando ambas implementaciones varias veces.
        final double speedup = countNumberOfFailedStudentsOlderThan20Helper(REPEATS);
        String msg = "Expected parallel version to run at least 1.2x faster but speedup was " + speedup;
        // La prueba falla si la versión paralela no supera el umbral esperado de 1.2x.
        assertTrue(msg, speedup > 1.2);
    }

}
