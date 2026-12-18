package dev.alimansour.tasks.sync

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import dev.alimansour.tasks.data.local.TaskEntity
import dev.alimansour.tasks.data.remote.RemoteTaskDto
import dev.alimansour.tasks.domain.model.SyncStatus
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Layer 1 (Slide 18): Pure Last-Write-Wins conflict resolution unit tests.
 */
@DisplayName("Layer 1: ConflictResolver LWW merge policy tests")
class ConflictResolverTest {

    private val resolver = ConflictResolver()

    @Test
    fun `accepts new remote task when missing locally`() {
        val remote = RemoteTaskDto(id = "u-1", title = "From cloud", updatedAt = 100L)

        val decision = resolver.resolve(local = null, remote = remote)

        val accept = assertThat(decision).isInstanceOf(MergeDecision.AcceptRemote::class)
        accept.transform { it.entity.syncStatus }.isEqualTo(SyncStatus.SYNCED)
        accept.transform { it.entity.title }.isEqualTo("From cloud")
    }

    @Test
    fun `ignores deleted remote task when missing locally`() {
        val remote = RemoteTaskDto(id = "u-1", title = "Gone", updatedAt = 100L, isDeleted = true)

        assertThat(resolver.resolve(local = null, remote = remote)).isEqualTo(MergeDecision.KeepLocal)
    }

    @Test
    fun `keeps local pending edit when local timestamp is newer than remote`() {
        val local = TaskEntity(
            id = "u-1",
            title = "Edited offline",
            syncStatus = SyncStatus.PENDING_UPDATE,
            updatedAt = 200L,
        )
        val remote = RemoteTaskDto(id = "u-1", title = "Older server copy", updatedAt = 150L)

        assertThat(resolver.resolve(local, remote)).isEqualTo(MergeDecision.KeepLocal)
    }

    @Test
    fun `accepts remote edit when remote timestamp is strictly newer than local pending edit`() {
        val local = TaskEntity(
            id = "u-1",
            title = "Edited offline",
            syncStatus = SyncStatus.PENDING_UPDATE,
            updatedAt = 200L,
        )
        val remote = RemoteTaskDto(id = "u-1", title = "Newer server edit", updatedAt = 300L)

        val decision = resolver.resolve(local, remote)

        val accept = assertThat(decision).isInstanceOf(MergeDecision.AcceptRemote::class)
        accept.transform { it.entity.title }.isEqualTo("Newer server edit")
        accept.transform { it.entity.syncStatus }.isEqualTo(SyncStatus.SYNCED)
    }

    @Test
    fun `hard-deletes synced local row when remote deletion is newer`() {
        val local = TaskEntity(
            id = "u-1",
            title = "Existing",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = 100L,
        )
        val remote = RemoteTaskDto(id = "u-1", title = "Existing", updatedAt = 150L, isDeleted = true)

        assertThat(resolver.resolve(local, remote)).isEqualTo(MergeDecision.HardDeleteLocal("u-1"))
    }
}
