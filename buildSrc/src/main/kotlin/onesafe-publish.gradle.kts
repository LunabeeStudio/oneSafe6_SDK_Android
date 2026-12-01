/*
 * Copyright (c) 2026 Lunabee Studio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.util.Locale

enum class PublishType {
    Android,
    CryptoAndroid,
    Java,
    Kmp,
}

plugins {
    `maven-publish`
    id("org.jetbrains.dokka")
    id("org.jetbrains.dokka-javadoc")
}

private val publishType: PublishType = when {
    project.name == "crypto-android" -> PublishType.CryptoAndroid
    project.plugins.hasPlugin("org.jetbrains.kotlin.multiplatform") -> PublishType.Kmp
    project.plugins.hasPlugin("android-library") -> PublishType.Android
    project.plugins.hasPlugin("java-library") -> PublishType.Java
    else -> error("Cannot determine the type of publication")
}

private val mavenCentralUsername = project.properties["mavenCentralUsername"]?.toString()
private val mavenCentralPassword = project.properties["mavenCentralPassword"]?.toString()

private val stagingDir = layout.buildDirectory
    .dir("staging-deploy")
    .get()
    .asFile

publishing {
    repositories {
        maven {
            setUrl(stagingDir)
        }
    }

    setupPublication()
}

/**
 * Entry point for setting publication detail.
 */
fun PublishingExtension.setupPublication() {
    publications {
        when (publishType) {
            PublishType.Android,
            PublishType.CryptoAndroid,
            -> create<MavenPublication>(project.name) {
                // version is set in project, so use after evaluate
                afterEvaluate {
                    setProjectDetails()
                    if (publishType == PublishType.CryptoAndroid) {
                        from(components["jceRelease"])
                    } else {
                        from(components["release"])
                    }
                    setPom()
                }
                val (dokkaJavadocJar, dokkaHtmlJar) = setupDokkaTasks()
                artifact(dokkaJavadocJar)
                artifact(dokkaHtmlJar)
            }

            PublishType.Java -> create<MavenPublication>(project.name) {
                // version is set in project, so use after evaluate
                afterEvaluate {
                    setProjectDetails()
                    setPom()
                }
                val (dokkaJavadocJar, dokkaHtmlJar) = setupDokkaTasks()
                from(components["java"])
                artifact(dokkaJavadocJar)
                artifact(dokkaHtmlJar)
            }

            PublishType.Kmp -> publications.withType<MavenPublication> {
                //  https://github.com/Kotlin/dokka/issues/1753
                val emptyDocsTask = tasks.register("${this.name}EmptyDocs", Jar::class.java) {
                    archiveClassifier = "javadoc"
                    archiveBaseName = "${project.name}-${this.name}"
                }
                artifact(emptyDocsTask)
                afterEvaluate {
                    setPom()
                }
            }
        }
    }
}

/**
 * Setup Maven publication from project details
 */
private fun MavenPublication.setProjectDetails() {
    this.groupId = project.group.toString()
    this.artifactId = project.name
    this.version = project.version.toString()
    logger.log(LogLevel.INFO, "Set publication details: groupId=$groupId, artifactId=$artifactId, version=$version")
}

/**
 * Setup Dokka manually to workaround https://github.com/Kotlin/dokka/issues/2956
 */
private fun setupDokkaTasks(): Pair<TaskProvider<Jar>, TaskProvider<Jar>> {
    val dokkaJavadocJar by tasks.registering(Jar::class) {
        description = "A Javadoc JAR containing Dokka Javadoc"
        from(tasks.dokkaGeneratePublicationJavadoc.flatMap { it.outputDirectory })
        archiveClassifier.set("javadoc")
    }

    val dokkaHtmlJar by tasks.registering(Jar::class) {
        description = "A HTML Documentation JAR containing Dokka HTML"
        from(tasks.dokkaGeneratePublicationHtml.flatMap { it.outputDirectory })
        archiveClassifier.set("html-doc")
    }

    return dokkaJavadocJar to dokkaHtmlJar
}

/**
 * Set POM file details.
 */
private fun MavenPublication.setPom() {
    val repoUrl = "https://github.com/LunabeeStudio/LBAndroid"
    pom {
        name.set(project.name.capitalized())
        description.set(project.description)
        url.set(ProjectConfig.LibraryUrl)

        organization {
            name.set("Lunabee Studio")
            url.set("https://www.lunabee.studio")
        }

        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }

        scm {
            connection.set(ProjectConfig.LibrarySsh)
            developerConnection.set(ProjectConfig.LibrarySsh)
            url.set(ProjectConfig.LibraryUrl)
        }

        developers {
            developer {
                id.set("Publisher")
                name.set("Publisher Lunabee")
                email.set("publisher@lunabee.com")
            }
        }
    }
}

afterEvaluate {
    if (publishType == PublishType.Android) {
        tasks.withType<PublishToMavenRepository>().configureEach {
            dependsOn(tasks.named("bundleReleaseAar"))
        }
    }
}

tasks.register("PrintCoordinates") {
    doLast {
        println("${project.group}:${project.name}:${project.version}")
    }
}

private fun String.capitalized(): String = if (this.isEmpty()) this else this[0].titlecase(Locale.getDefault()) + this.substring(1)
