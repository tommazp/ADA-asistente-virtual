// Prueba el núcleo de ADA (llamada, charla con Claude, voz y animación) en la computadora, sin teléfono.
plugins { id("org.jetbrains.kotlin.jvm") }
sourceSets { main { kotlin.srcDir("../app/src/main/java/app/ada/movil/core") }; test { kotlin.srcDir("java") } }
kotlin { jvmToolchain(21) }
dependencies { implementation("org.json:json:20240303"); testImplementation("junit:junit:4.13.2") }
