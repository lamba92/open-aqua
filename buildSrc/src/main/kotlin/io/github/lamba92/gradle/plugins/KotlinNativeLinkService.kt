package io.github.lamba92.gradle.plugins

import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

abstract class KotlinNativeLinkService : BuildService<BuildServiceParameters.None>
