package core.data.testing

import android.content.Intent
import core.data.homerole.IHomeRoleSource
import kotlinx.coroutines.flow.MutableStateFlow

class FakeHomeRoleSource(isHomeRoleHeld: Boolean = true) : IHomeRoleSource {
    override val isHomeRoleHeld: MutableStateFlow<Boolean> = MutableStateFlow(isHomeRoleHeld)

    override fun createHomeRoleRequestIntent(): Intent? = null

    override fun refreshHomeRole() = Unit

    fun setHomeRoleHeld(isHeld: Boolean) {
        isHomeRoleHeld.value = isHeld
    }
}
