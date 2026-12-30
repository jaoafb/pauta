package app.pauta.domain.error

sealed class PautaException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

sealed class DomainError(val userMessage: String) {
    data class Validation(val message: String) : DomainError(message)
    data class Duplicate(val message: String) : DomainError(message)
    data class NotFound(val message: String) : DomainError(message)
}

class DomainException(val error: DomainError, cause: Throwable? = null) :
    PautaException(error.userMessage, cause)

fun failValidation(message: String): Nothing =
    throw DomainException(DomainError.Validation(message))

fun failDuplicate(message: String): Nothing =
    throw DomainException(DomainError.Duplicate(message))

fun failNotFound(message: String): Nothing =
    throw DomainException(DomainError.NotFound(message))
