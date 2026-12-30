allprojects {
    tasks.register("printTestCp") {
        doLast {
            val cp = configurations.findByName("debugUnitTestRuntimeClasspath")
                ?.files?.joinToString(":") { it.absolutePath } ?: ""
            println("TESTCP=$cp")
        }
    }
}
