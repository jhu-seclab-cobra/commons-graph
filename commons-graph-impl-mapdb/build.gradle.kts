dependencies {
    api(libs.mapdb.core)
    api(project(":jhu-seclab-cobra-commons-graph"))
    implementation(libs.cobra.commons.value)
    implementation(libs.kotlin.logging)
    implementation(libs.slf4j.api)
    testImplementation(libs.logback.classic)
}
