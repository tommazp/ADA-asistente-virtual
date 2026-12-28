package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class SignosTest {
    private fun eq(a: String, b: String) = assertEquals(b, Signs.show(a))
    @Test fun simbolos() {
        eq("Hace 23 grados y el día viene con tormenta, con 19 de mínima y 26 de máxima. Hay 96 por ciento de chance de lluvia.", "Hace 23° y el día viene con tormenta, con 19° de mínima y 26° de máxima. Hay 96% de chance de lluvia.")
        eq("Son veintitrés grados y noventa y seis por ciento de humedad.", "Son 23° y 96% de humedad."); eq("5 grados bajo cero", "−5°"); eq("hace menos 5 grados", "hace −5°"); eq("72 grados Fahrenheit", "72 °F"); eq("un grado", "1°")
        eq("2 más 2 es 4", "2 + 2 = 4"); eq("dos más dos son cuatro", "2 + 2 = 4"); eq("2 más 3 más 4 da 9.", "2 + 3 + 4 = 9."); eq("10 menos 3", "10 − 3"); eq("3 por 4 es igual a 12", "3 × 4 = 12"); eq("12 dividido por 4 es 3", "12 ÷ 4 = 3"); eq("El 15 por ciento de 200 pesos son 30 pesos", "El 15% de $200 son $30")
        eq("3 coma 5 por 2", "3,5 × 2"); eq("5 al cuadrado", "5²"); eq("raíz cuadrada de 16", "√16"); eq("a 80 kilómetros por hora", "a 80 km/h"); eq("20 dólares", "US$ 20"); eq("5 mil pesos", "$5 mil"); eq("40 metros cuadrados", "40 m²"); eq("**30 por ciento**", "**30%**")
    }
    @Test fun loQueNoEsCuenta() {
        for (x in listOf("Son las 5 menos 10.", "a las cinco menos diez", "la 1 menos 5", "uno por uno", "más o menos 20", "No tengo más", "Fui por 3 cosas", "3 veces por día", "dos por tres", "Tres personas más llegaron", "100 pesos mexicanos", "2 grados de libertad", "`2 más 2`", "Poné menos sal", "1. Agua", "por ciento"))  eq(x, x)
        eq("al menos 5 grados", "al menos 5°"); eq("más o menos 20 grados", "más o menos 20°"); eq("https://a.com/2 más 2 y 5 por ciento", "https://a.com/2 más 2 y 5%"); eq("", "")
    }
}
