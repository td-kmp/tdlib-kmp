package io.xbot.convention

import com.vanniktech.maven.publish.MavenPublishBaseExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

fun Project.configureTdlibPublishing(artifactId: String, pomName: String) {
    group = TDLIB_GROUP_ID
    version = tdlibArtifactVersion()
    extensions.configure<MavenPublishBaseExtension> {
        publishToMavenCentral()
        // Only CI has the key; publishToMavenLocal must work without it.
        if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
        coordinates(TDLIB_GROUP_ID, artifactId, version.toString())
        pom {
            name.set(pomName)
            description.set("TDLib (Telegram Database Library) for Kotlin Multiplatform")
            inceptionYear.set("2026")
            url.set("https://github.com/td-kmp/tdlib-kmp")
            licenses {
                license {
                    name.set("Boost Software License 1.0")
                    url.set("https://www.boost.org/LICENSE_1_0.txt")
                    distribution.set("https://www.boost.org/LICENSE_1_0.txt")
                }
            }
            developers {
                developer {
                    id.set("xephosbot")
                    name.set("xephosbot")
                    email.set("xephosbot@gmail.com")
                    url.set("https://github.com/xephosbot/")
                    organization.set("td-kmp")
                    organizationUrl.set("https://github.com/td-kmp/")
                }
            }
            scm {
                url.set("https://github.com/td-kmp/tdlib-kmp/")
                connection.set("scm:git:git://github.com/td-kmp/tdlib-kmp.git")
                developerConnection.set("scm:git:ssh://git@github.com/td-kmp/tdlib-kmp.git")
            }
        }
    }
}
