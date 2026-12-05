// Runs the real migrations against a throwaway local PostgreSQL and checks the
// security rules. No Supabase project or network service is needed.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(17) }

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.embedded.postgres)
    testImplementation(platform(libs.embedded.postgres.bom))
    testImplementation(libs.embedded.postgres.windows)
    testImplementation(libs.embedded.postgres.linux)
    testImplementation(libs.postgresql)
}

tasks.test {
    systemProperty("migrations.dir", rootProject.file("supabase/migrations").absolutePath)
    inputs.dir(rootProject.file("supabase/migrations"))
}
