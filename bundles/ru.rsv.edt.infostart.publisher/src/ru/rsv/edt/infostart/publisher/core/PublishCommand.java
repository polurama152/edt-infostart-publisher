package ru.rsv.edt.infostart.publisher.core;

import java.util.Objects;

/**
 * Сценарий команды публикации: проверки → подтверждение → (отдельное подтверждение повтора) →
 * один вызов API → показ результата → сохранение последней версии только при истинном SUCCESS.
 */
public final class PublishCommand {

    private final PublishCoordinator coordinator;

    public PublishCommand(PublishCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator");
    }

    public PublishOutcome run(ExtensionProjectInfo project, PublishPrompter prompter) {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(prompter, "prompter");

        PublishPreparation preparation = coordinator.prepare(project);
        if (!preparation.ready) {
            prompter.showBlocked(preparation);
            return PublishOutcome.blocked(preparation);
        }
        if (!prompter.confirmPublish(preparation)) {
            return PublishOutcome.cancelled(preparation, "Публикация отменена пользователем. Запрос к API не отправлялся.");
        }
        if (!preparation.gate.isOpen() && !prompter.confirmWithoutTests(preparation)) {
            return PublishOutcome.cancelled(preparation,
                    "Публикация без успешного YAxUnit-прогона отменена пользователем. Запрос к API не отправлялся.");
        }
        if (preparation.repeatVersion && !prompter.confirmRepeatVersion(preparation)) {
            return PublishOutcome.cancelled(preparation,
                    "Повторная публикация версии отменена пользователем. Запрос к API не отправлялся.");
        }

        // coordinator.publish повторно перепроверяет версию/файл и делает не более одного POST.
        PublishOutcome outcome = coordinator.publish(project, true);
        if (outcome.getStatus() == PublishOutcome.Status.SUCCESS) {
            prompter.showSuccess(outcome);
        } else if (outcome.getStatus() == PublishOutcome.Status.BLOCKED) {
            prompter.showBlocked(outcome.getPreparation());
        } else {
            prompter.showFailure(outcome);
        }
        return outcome;
    }
}
