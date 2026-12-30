package pt.aguiarvieira.tromba.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.DomainAllow
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.EmailDomainBlock
import pt.aguiarvieira.tromba.core.model.IpBlock
import pt.aguiarvieira.tromba.core.model.ManagedHashtag
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.userMessage

/** Lists that moderators add to and take from, and that show each change at once. */
internal abstract class EditableListsViewModel : ViewModel() {
    private val mutableMessage = MutableStateFlow<Int?>(null)

    /** What happened to the latest change, until shown. */
    val message: StateFlow<Int?> = mutableMessage.asStateFlow()
    private val mutableWorking = MutableStateFlow(false)
    val working: StateFlow<Boolean> = mutableWorking.asStateFlow()

    /** @param onDone called once the server took it. */
    protected fun work(done: Int? = R.string.admin_saved, onDone: () -> Unit = {}, call: suspend () -> Unit) {
        if (mutableWorking.value) return
        mutableWorking.value = true
        viewModelScope.launch {
            try {
                call()
                mutableMessage.value = done
                onDone()
            } catch (e: BackendException) {
                mutableMessage.value = e.userMessage
            } finally {
                mutableWorking.value = false
            }
        }
    }

    /** Shows the change at once, and takes it back if the server refuses. */
    protected fun <T> optimistic(list: PagedList<T>, change: (List<T>) -> List<T>, call: suspend () -> Unit) {
        val before = list.state.value.items
        list.change(change)
        viewModelScope.launch {
            try {
                call()
            } catch (e: BackendException) {
                if (before != null) list.change { before }
                mutableMessage.value = e.userMessage
            }
        }
    }

    fun onMessageShown() {
        mutableMessage.value = null
    }
}

internal class FederationViewModel(session: Session) : EditableListsViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val blocks = PagedList(viewModelScope) { administration.domainBlocks(it) }
    val allows = PagedList(viewModelScope) { administration.domainAllows(it) }

    fun save(block: DomainBlock, onDone: () -> Unit) = work(onDone = onDone) {
        val saved = administration.saveDomainBlock(block)
        if (block.id == null) {
            blocks.change { listOf(saved) + it }
        } else {
            blocks.change { list -> list.map { if (it.id == saved.id) saved else it } }
        }
    }

    fun delete(block: DomainBlock) {
        val id = block.id ?: return
        optimistic(blocks, { list -> list.filterNot { it.id == id } }) { administration.deleteDomainBlock(id) }
    }

    fun allow(domain: String, onDone: () -> Unit) = work(onDone = onDone) {
        val allowed = administration.allowDomain(domain.trim())
        allows.change { listOf(allowed) + it }
    }

    fun delete(allow: DomainAllow) = optimistic(allows, { list -> list.filterNot { it.id == allow.id } }) {
        administration.deleteDomainAllow(allow.id)
    }
}

internal class EmailDomainsViewModel(session: Session) : EditableListsViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val blocks = PagedList(viewModelScope) { administration.emailDomainBlocks(it) }

    fun block(domain: String, allowWithApproval: Boolean, onDone: () -> Unit) = work(onDone = onDone) {
        val block = administration.blockEmailDomain(domain.trim(), allowWithApproval)
        blocks.change { listOf(block) + it }
    }

    fun delete(block: EmailDomainBlock) = optimistic(blocks, { list -> list.filterNot { it.id == block.id } }) {
        administration.deleteEmailDomainBlock(block.id)
    }
}

internal class IpRulesViewModel(session: Session) : EditableListsViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val rules = PagedList(viewModelScope) { administration.ipBlocks(it) }

    fun save(rule: IpBlock, onDone: () -> Unit) = work(onDone = onDone) {
        val saved = administration.saveIpBlock(rule)
        if (rule.id == null) {
            rules.change { listOf(saved) + it }
        } else {
            rules.change { list -> list.map { if (it.id == saved.id) saved else it } }
        }
    }

    fun delete(rule: IpBlock) {
        val id = rule.id ?: return
        optimistic(rules, { list -> list.filterNot { it.id == id } }) { administration.deleteIpBlock(id) }
    }
}

internal class HashtagsViewModel(session: Session) : EditableListsViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val hashtags = PagedList(viewModelScope) { administration.hashtags(it) }

    fun change(hashtag: ManagedHashtag, transform: (ManagedHashtag) -> ManagedHashtag) {
        val changed = transform(hashtag)
        optimistic(hashtags, { list -> list.map { if (it.id == hashtag.id) changed else it } }) {
            administration.saveHashtag(changed)
        }
    }
}
