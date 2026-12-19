package ru.rsv.edt.infostart.publisher.ui;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;

/**
 * Извлечение проекта из текущего выделения EDT.
 */
public final class SelectionSupport {

    private SelectionSupport() {
    }

    /**
     * Возвращает проект для первого элемента structured selection.
     * Поддерживает {@link IProject}, любой {@link IResource} и {@link IAdaptable}.
     */
    public static IProject findProject(ISelection selection) {
        if (!(selection instanceof IStructuredSelection)) {
            return null;
        }
        IStructuredSelection structured = (IStructuredSelection) selection;
        if (structured.isEmpty()) {
            return null;
        }
        Object element = structured.getFirstElement();
        if (element instanceof IProject) {
            return (IProject) element;
        }
        if (element instanceof IResource) {
            return ((IResource) element).getProject();
        }
        if (element instanceof IAdaptable) {
            return ((IAdaptable) element).getAdapter(IProject.class);
        }
        return null;
    }
}
