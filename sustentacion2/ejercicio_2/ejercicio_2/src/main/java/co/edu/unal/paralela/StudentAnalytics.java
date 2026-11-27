package co.edu.unal.paralela;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Stream;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.Map.Entry;

/**
 * Una clase 'envoltorio' (wrapper) para varios métodos analíticos.
 */
public final class StudentAnalytics {
    /**
     * Calcula secuencialmente la edad promedio de todos los estudientes registrados y activos 
     * utilizando ciclos.
     *
     * @param studentArray Datos del estudiante para la clase.
     * @return Edad promedio de los estudiantes registrados
     */
    public double averageAgeOfEnrolledStudentsImperative(
            final Student[] studentArray) {
        List<Student> activeStudents = new ArrayList<Student>();

        for (Student s : studentArray) {
            if (s.checkIsCurrent()) {
                activeStudents.add(s);
            }
        }

        double ageSum = 0.0;
        for (Student s : activeStudents) {
            ageSum += s.getAge();
        }

        return ageSum / (double) activeStudents.size();
    }

    /**
     * Calcula la edad promedio de todos los estudiantes registrados y activos usando
     * streams paralelos. Refleja la funcionalidad de 
     * averageAgeOfEnrolledStudentsImperative sin utilizar ciclos tradicionales.
     *
     * EXPLICACIÓN PARA LA SUSTENTACIÓN:
     * 1. Arrays.stream(studentArray).parallel(): Convierte el arreglo en un Stream distribuido
     *    entre múltiples hilos (ForkJoinPool.commonPool).
     * 2. filter(Student::checkIsCurrent): Filtra concurrentemente únicamente los estudiantes activos.
     * 3. mapToDouble(Student::getAge): Convierte el objeto a un DoubleStream primitivo para evitar
     *    boxing/unboxing y permitir operaciones matemáticas eficientes.
     * 4. average().orElse(0.0): Operación terminal de reducción que calcula la media en paralelo
     *    y retorna el valor (o 0.0 si la lista estuviera vacía).
     *
     * @param studentArray Datos del estudiante para esta clase.
     * @return Edad promedio de los estudiantes registrados
     */
    public double averageAgeOfEnrolledStudentsParallelStream(
            final Student[] studentArray) {
        return Arrays.stream(studentArray)
                .parallel()
                .filter(s -> s.checkIsCurrent())
                .mapToDouble(s -> s.getAge())
                .average()
                .orElse(0.0);
    }

    /**
     * Calcula secuencialmente -usando ciclos- el nombre más común de todos los estudiantes 
     * que no están activos en la clase.
     *
     * @param studentArray Datos del estudiante para esta clase.
     * @return Nombre más común de los estudiantes inactivos.
     */
    public String mostCommonFirstNameOfInactiveStudentsImperative(
            final Student[] studentArray) {
        List<Student> inactiveStudents = new ArrayList<Student>();

        for (Student s : studentArray) {
            if (!s.checkIsCurrent()) {
                inactiveStudents.add(s);
            }
        }

        Map<String, Integer> nameCounts = new HashMap<String, Integer>();

        for (Student s : inactiveStudents) {
            if (nameCounts.containsKey(s.getFirstName())) {
                nameCounts.put(s.getFirstName(),
                        new Integer(nameCounts.get(s.getFirstName()) + 1));
            } else {
                nameCounts.put(s.getFirstName(), 1);
            }
        }

        String mostCommon = null;
        int mostCommonCount = -1;
        for (Map.Entry<String, Integer> entry : nameCounts.entrySet()) {
            if (mostCommon == null || entry.getValue() > mostCommonCount) {
                mostCommon = entry.getKey();
                mostCommonCount = entry.getValue();
            }
        }

        return mostCommon;
    }

    /**
     * Calcula el nombre más común de todos los estudiantes que no están activos
     * en la clase utilizando streams paralelos. Refleja la funcionalidad 
     * de mostCommonFirstNameOfInactiveStudentsImperative sin usar ciclos.
     *
     * EXPLICACIÓN PARA LA SUSTENTACIÓN:
     * 1. Arrays.stream(studentArray).parallel(): Divide el procesamiento del arreglo entre los hilos del pool.
     * 2. filter(s -> !s.checkIsCurrent()): Conserva únicamente los estudiantes que no están activos.
     * 3. collect(Collectors.groupingBy(Student::getFirstName, Collectors.counting())):
     *    Agrupa por nombre y cuenta ocurrencias. Se utiliza standard groupingBy (downstream reduction por partición)
     *    en lugar de groupingByConcurrent, ya que groupingBy evita la contención en un único ConcurrentMap bloqueado
     *    por múltiples hilos, logrando un speedup significativamente mayor.
     * 4. entrySet().stream().max(Map.Entry.comparingByValue()): Obtiene la entrada clave-valor con el conteo más alto.
     * 5. map(Map.Entry::getKey).orElse(null): Retorna el nombre con más repeticiones.
     *
     * @param studentArray Datos de estudiantes para la clase.
     * @return Nombre más común de los estudiantes inactivos.
     */
    public String mostCommonFirstNameOfInactiveStudentsParallelStream(
            final Student[] studentArray) {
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

    /**
     * calcula secuencialmente el número de estudiantes que han perdido el curso 
     * que son mayores de 20 años. Una calificación de perdido es cualquiera por debajo de 65 
     * 65. Un estudiante ha perdido el curso si tiene una calificación de perdido 
     * y no está activo en la actuialidad
     *
     * @param studentArray Datos del estudiante para la clase.
     * @return Cantidad de calificacione sperdidas de estudiantes mayores de 20 años de edad.
     */
    public int countNumberOfFailedStudentsOlderThan20Imperative(
            final Student[] studentArray) {
        int count = 0;
        for (Student s : studentArray) {
            if (!s.checkIsCurrent() && s.getAge() > 20 && s.getGrade() < 65) {
                count++;
            }
        }
        return count;
    }

    /**
     * Calcula el número de estudiantes que han perdido el curso 
     * que son mayores de 20 años de edad. Una calificación de reprobado está por debajo de 65. 
     * Un estudiante ha perdido el curso si tiene calificación de reprobado y no está activo.
     * Refleja la funcionalidad de countNumberOfFailedStudentsOlderThan20Imperative sin ciclos.
     *
     * EXPLICACIÓN PARA LA SUSTENTACIÓN:
     * 1. Arrays.stream(studentArray).parallel(): Distribución paralela de los elementos.
     * 2. filter(s -> !s.checkIsCurrent() && s.getAge() > 20 && s.getGrade() < 65): Predicado
     *    compuesto ejecutado en paralelo sin dependencias entre elementos.
     * 3. count(): Operación terminal de reducción que cuenta concurrentemente los elementos coincidentes.
     * 4. Cast a (int) según la firma del método requerida.
     *
     * @param studentArray Datos del estudiante para la clase.
     * @return Cantidad de calificaciones perdidas de estudiantes mayores de 20 años de edad.
     */
    public int countNumberOfFailedStudentsOlderThan20ParallelStream(
            final Student[] studentArray) {
        return (int) Arrays.stream(studentArray)
                .parallel()
                .filter(s -> !s.checkIsCurrent() && s.getAge() > 20 && s.getGrade() < 65)
                .count();
    }
}
