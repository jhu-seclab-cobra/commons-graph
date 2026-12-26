dependencies {
    api(project(":jhu-seclab-cobra-commons-graph"))
}

val main by sourceSets.getting
val measure by sourceSets.creating {
    compileClasspath += main.output
    runtimeClasspath += main.output
}
configurations[measure.implementationConfigurationName].extendsFrom(configurations["implementation"])

val verifyQueries by tasks.registering(JavaExec::class) {
    classpath = measure.runtimeClasspath
    mainClass.set("edu.jhu.cobra.commons.graph.datalog.MeasurementKt")
    args("verify")
    maxHeapSize = "2g"
}

tasks.register<JavaExec>("measure") {
    dependsOn(verifyQueries)
    classpath = measure.runtimeClasspath
    mainClass.set("edu.jhu.cobra.commons.graph.datalog.MeasurementKt")
    args("measure")
}
