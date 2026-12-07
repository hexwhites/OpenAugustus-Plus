plugins {
    java
}

group = "net.augustus"
version = "b4.23.7"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

val javafxVersion = "17.0.21"
val javafxModules = listOf("base", "graphics", "controls", "media", "web", "swing")

dependencies {
    implementation(files("libs/augustus-runtime-deps.jar"))
    implementation(files("libs/augustus-compat-guava.jar"))
    implementation("org.apache.commons:commons-lang3:3.3.2") { isTransitive = false }
    implementation("net.java.jinput:jinput:2.0.5") { isTransitive = false }
    implementation("net.java.jutils:jutils:1.0.0") { isTransitive = false }

    // Discord JDA (транзитивные зависимости нужны: OkHttp, websocket, Jackson и т.д.)
    implementation("net.dv8tion:JDA:5.6.1") {
        exclude(module = "opus-java") // нативный аудио-модуль, нужен только для голоса
    }
    // SLF4J 1.7.x, а не 2.x (причина ниже)
    implementation("org.slf4j:slf4j-api:1.7.36")
    implementation("org.slf4j:slf4j-simple:1.7.36")

    compileOnly("org.projectlombok:lombok:1.18.30")
    annotationProcessor("org.projectlombok:lombok:1.18.30")
    compileOnly("com.google.code.findbugs:jsr305:3.0.2")
    compileOnly("org.jetbrains:annotations:24.0.1")
    javafxModules.forEach { compileOnly("org.openjfx:javafx-$it:$javafxVersion:linux") { isTransitive = false } }
}

tasks.compileJava {
    options.release = 8
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-nowarn", "-Xlint:none", "-Xmaxerrs", "5000"))
    options.isFork = true
    options.forkOptions.memoryMaximumSize = "4g"
}

tasks.processResources {
    exclude("META-INF/MANIFEST.MF")
}

tasks.jar {
    archiveFileName = "OpenAugustus-Plus.jar"
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes(
            "Main-Class" to "Start",
            "Implementation-Title" to "OpenAugustus+",
            "Implementation-Version" to project.version
        )
    }
    from({
        configurations.runtimeClasspath.get().files.reversed().map { zipTree(it).matching { include("**/*.class") } }
    })
}

tasks.register<JavaExec>("runClient") {
    group = "application"
    description = "Builds the client and launches it on Java 8 from the run directory."
    classpath(tasks.jar)
    mainClass = "Start"
    workingDir = layout.projectDirectory.dir("run").asFile
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(8) }
    jvmArgs("-Xmx2G")
    doFirst { workingDir.mkdirs() }
}
