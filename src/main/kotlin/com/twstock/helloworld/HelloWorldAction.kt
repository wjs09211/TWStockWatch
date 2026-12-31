package com.twstock.helloworld

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages

class HelloWorldAction : AnAction(), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        Messages.showInfoMessage(e.project, "Hello World!", "TW Stock Hello")
    }
}
