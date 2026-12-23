package ru.rsv.edt.infostart.publisher.core;

import java.util.List;
import java.util.Set;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.emf.ecore.EObject;

import com._1c.g5.designer.ssh.client.operation.IDbStructureChange;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseConfigurationChange;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseUpdateCallback;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseUpdateConflictResolver;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseConflictResolution;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseConflictResolutionResult;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.v2.IInfobaseSynchronizationFlow;
import com._1c.g5.v8.dt.platform.services.model.InfobaseReference;

/**
 * Молчаливый callback обновления ИБ: подтверждаем изменение структуры и отдаём приоритет
 * изменениям проекта. Используется и самостоятельным запуском YAxUnit, и кнопкой
 * «Синхронизировать ИБ».
 */
final class SilentInfobaseUpdateCallback implements IInfobaseUpdateCallback {
    @Override
    public InfobaseConflictResolution resolveInfobaseChanges(IProject project, InfobaseReference infobase,
            Set<EObject> changedLocal, Set<EObject> changedRemote, Set<String> changedProperties,
            IInfobaseConfigurationChange change, IInfobaseUpdateConflictResolver resolver,
            IInfobaseUpdateConflictResolver.IConflictResolveAssist assist,
            IInfobaseSynchronizationFlow flow, IProgressMonitor monitor) {
        return new InfobaseConflictResolution(InfobaseConflictResolutionResult.OVERRIDDEN);
    }

    @Override
    public boolean onConfirm(IProject project, InfobaseReference infobase,
            List<IDbStructureChange> changes, IProgressMonitor monitor) {
        return true;
    }
}
