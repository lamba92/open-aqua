group = "io.github.lamba92.openaqua"
version =
    providers
        .environmentVariable("OPENAQUA_VERSION")
        .orElse("9999.0.0.0")
        .get()

tasks {
    if ("clean" !in names) {
        register("clean") {
            delete(layout.buildDirectory)
        }
    }
}
