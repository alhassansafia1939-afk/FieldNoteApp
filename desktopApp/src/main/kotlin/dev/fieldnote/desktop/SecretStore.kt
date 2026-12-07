package dev.fieldnote.desktop

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit

/**
 * Keeps the researcher's cloud API key out of the project, the database and the logs.
 *
 * macOS: the login Keychain via the `security` tool. Linux: the Secret Service via `secret-tool`
 * when installed. Otherwise a file in the private data folder readable only by the user.
 * The key is passed to the tools on standard input, never as a command-line argument.
 */
internal class SecretStore(private val fallbackFile: File = File(AppDirectories.data, "cloud-key")) {
    /** Reads the stored key, or `null`. */
    fun read(account: String): String? = when {
        AppDirectories.isMac -> run(listOf("security", "find-generic-password", "-a", account, "-s", SERVICE, "-w"))
        AppDirectories.isLinux && hasSecretTool -> run(
            listOf("secret-tool", "lookup", "service", SERVICE, "account", account)
        )
        else -> fileFor(account).takeIf { it.exists() }?.readText()?.trim()
    }?.takeIf { it.isNotEmpty() }

    /** Stores [secret], replacing any previous value. */
    fun write(account: String, secret: String) {
        when {
            AppDirectories.isMac -> run(
                listOf("security", "-i"),
                input = "add-generic-password -U -a \"$account\" -s \"$SERVICE\" -w \"${secret.replace("\"", "")}\"\n",
            )
            AppDirectories.isLinux && hasSecretTool -> run(
                listOf("secret-tool", "store", "--label=Fieldnote API key", "service", SERVICE, "account", account),
                input = secret,
            )
            else -> writePrivateFile(fileFor(account), secret)
        }
    }

    /** Deletes the stored key. */
    fun delete(account: String) {
        when {
            AppDirectories.isMac -> run(listOf("security", "delete-generic-password", "-a", account, "-s", SERVICE))
            AppDirectories.isLinux && hasSecretTool -> run(
                listOf("secret-tool", "clear", "service", SERVICE, "account", account)
            )
            else -> fileFor(account).delete()
        }
    }

    private val hasSecretTool: Boolean by lazy { run(listOf("which", "secret-tool")) != null }

    private fun fileFor(account: String) = File(fallbackFile.parentFile, "${fallbackFile.name}-$account")

    private fun writePrivateFile(file: File, secret: String) {
        file.parentFile.mkdirs()
        file.writeText(secret)
        try {
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        } catch (_: UnsupportedOperationException) {
            // Windows: the file lives in the user's private %APPDATA% folder, which other users cannot read.
            file.setReadable(false, false)
            file.setReadable(true, true)
        }
    }

    private fun run(command: List<String>, input: String? = null): String? = try {
        val process = ProcessBuilder(command).redirectErrorStream(false).start()
        input?.let { text -> process.outputStream.use { it.write(text.toByteArray()) } } ?: process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0) output else null
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val SERVICE = "Fieldnote"
        const val TIMEOUT_SECONDS = 10L
    }
}
