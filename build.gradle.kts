plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
}

tasks.register("formatCheck") {
    group = "verification"
    description = "Checks project source, config, and Markdown files for tab indentation and trailing whitespace."

    val projectDirFile = layout.projectDirectory.asFile
    doLast {
        val checkedExtensions = setOf("kt", "kts", "xml", "md", "yml", "yaml", "toml", "properties", "pro")
        val targetRoots = listOf(
            File(projectDirFile, "app/src"),
            File(projectDirFile, "gradle"),
            File(projectDirFile, "docs"),
            File(projectDirFile, ".github"),
        )
        val rootFiles = listOf(
            "build.gradle.kts",
            "settings.gradle.kts",
            "gradle.properties",
            "app/proguard-rules.pro",
            ".env.example",
            "AGENTS.md",
            "DESIGN.md",
            "README.md",
            "CHANGELOG.md",
            "SECURITY.md",
        ).map { File(projectDirFile, it) }

        val candidateFiles = buildList {
            addAll(rootFiles.filter { it.isFile })
            targetRoots.filter { it.isDirectory }.forEach { root ->
                root.walkTopDown()
                    .filter { it.isFile && it.extension.lowercase() in checkedExtensions }
                    .forEach { add(it) }
            }
        }

        val violations = mutableListOf<String>()
        candidateFiles.forEach { file ->
            file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                val lineNo = index + 1
                val rel = file.relativeTo(projectDirFile).invariantSeparatorsPath
                if (line.contains('\t')) {
                    violations += "$rel:$lineNo contains a tab character"
                }
                if (line.endsWith(' ')) {
                    violations += "$rel:$lineNo has trailing spaces"
                }
            }
        }

        if (violations.isNotEmpty()) {
            throw GradleException("Formatting violations found:\n${violations.joinToString("\n")}")
        }
        println("formatCheck passed (${candidateFiles.size} files verified)")
    }
}
