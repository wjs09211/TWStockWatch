package com.twstock.ui

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory

class StockToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = StockPanel()
        val content = ContentFactory.getInstance().createContent(panel, null, false)
        content.setDisposer(panel)
        toolWindow.contentManager.addContent(content)
    }
}

/** 只供開發用：`runIde` 會帶上 twstock.autoOpen，開專案就直接顯示台股視窗。 */
class AutoOpenActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        if (!java.lang.Boolean.getBoolean("twstock.autoOpen")) return
        val manager = ToolWindowManager.getInstance(project)
        manager.invokeLater { manager.getToolWindow("TW Stock")?.activate(null) }
    }
}
