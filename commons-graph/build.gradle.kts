dependencies {
    api(libs.cobra.commons.value)
    implementation(libs.kotlin.logging)
    implementation(libs.slf4j.api)
    testImplementation(libs.logback.classic)
}

// DesignLinkTest reads the design pages and the sources of every module, so a change of those alone reruns the task.
tasks.named<Test>("test") {
    inputs.dir("../docs").withPropertyName("designPages").withPathSensitivity(PathSensitivity.RELATIVE)
    listOf(".", "../commons-graph-impl-jgrapht", "../commons-graph-impl-mapdb", "../commons-graph-impl-neo4j")
        .forEach { module ->
            inputs.dir("$module/src/main/kotlin").withPathSensitivity(PathSensitivity.RELATIVE)
        }
}
