package core.util

import android.content.Context
import android.content.Intent
import com.jakewharton.processphoenix.ProcessPhoenix

class IRailProcessImpl(private val context: Context) : IRailProcess {
    override fun restartToHome() {
        val homeIntent: Intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ProcessPhoenix.triggerRebirth(context, homeIntent)
    }

    override fun isRestartHelperProcess(): Boolean = ProcessPhoenix.isPhoenixProcess(context)
}
