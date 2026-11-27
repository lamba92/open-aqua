package io.github.lamba92.openaqua.app

import io.github.lamba92.openaqua.app.instance.acquireOrNotify
import io.github.lamba92.openaqua.app.instance.releaseAppInstanceLock
import io.github.lamba92.openaqua.app.permission.isProcessElevated
import io.github.lamba92.openaqua.app.permission.relaunchElevated

fun main(args: Array<String>) {
    acquireOrNotify()
    if (isProcessElevated()) {
        runOpenAquaApp(args = args)
    } else {
        releaseAppInstanceLock()
        relaunchElevated(args)
    }
}
