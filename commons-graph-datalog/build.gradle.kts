import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

repositories {
    exclusiveContent {
        forRepository {
            ivy {
                url = uri("https://github.com/HarvardPL/formulog/releases/download")
                patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
                metadataSources { artifact() }
            }
        }
        filter { includeModule("edu.harvard.seas.pl", "formulog") }
    }
}

dependencies {
    api(project(":jhu-seclab-cobra-commons-graph"))
}

val main = sourceSets.getByName("main")
val measure = sourceSets.create("measure") {
    compileClasspath += main.output
    runtimeClasspath += main.output
}
configurations[measure.implementationConfigurationName].extendsFrom(configurations["implementation"])

// The measurement source set times the production phases without making them public.
tasks.named<KotlinCompile>("compileMeasureKotlin") {
    friendPaths.from(tasks.named<KotlinCompile>("compileKotlin").flatMap { it.destinationDirectory })
}

dependencies {
    add(measure.implementationConfigurationName, libs.formulog)
}

val verifyQueries = tasks.register<JavaExec>("verifyQueries") {
    classpath = measure.runtimeClasspath
    mainClass.set("edu.jhu.cobra.commons.graph.datalog.MeasurementKt")
    args("verify")
    maxHeapSize = "2g"
}

tasks.register<JavaExec>("measure") {
    dependsOn(verifyQueries)
    classpath = measure.runtimeClasspath
    mainClass.set("edu.jhu.cobra.commons.graph.datalog.MeasurementKt")
    args(
        providers.gradleProperty("measurement").orElse("measure").get(),
        providers.gradleProperty("samplesDir").orElse(layout.buildDirectory.get().asFile.path).get(),
    )
}
