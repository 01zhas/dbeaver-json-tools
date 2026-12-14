package dev.jsontools.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.expressions.EvaluationResult;
import org.eclipse.core.expressions.Expression;
import org.eclipse.core.expressions.ExpressionInfo;
import org.eclipse.core.expressions.IEvaluationContext;
import org.eclipse.ui.ISources;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.handlers.IHandlerActivation;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Text;

/**
 * Makes Select all, Copy, Cut, Paste work in a text field that lives inside a DBeaver part.
 * Without it the workbench sends these commands to the part's own handler (the SQL editor or the result grid).
 */
final class EditKeys {
    private EditKeys() {
    }

    static void install(Text text) {
        IHandlerService service = PlatformUI.getWorkbench().getService(IHandlerService.class);
        if (service == null) {
            return;
        }
        Expression focused = new Expression() {
            @Override
            public EvaluationResult evaluate(IEvaluationContext context) {
                return EvaluationResult.valueOf(!text.isDisposed() && text.isFocusControl());
            }

            @Override
            public void collectExpressionInfo(ExpressionInfo info) {
                info.addVariableNameAccess(ISources.ACTIVE_PART_NAME);
                info.addVariableNameAccess(ISources.ACTIVE_FOCUS_CONTROL_NAME);
            }
        };
        List<IHandlerActivation> active = new ArrayList<>();
        add(service, active, text, focused, "org.eclipse.ui.edit.selectAll", Text::selectAll);
        add(service, active, text, focused, "org.eclipse.ui.edit.copy", Text::copy);
        add(service, active, text, focused, "org.eclipse.ui.edit.cut", Text::cut);
        add(service, active, text, focused, "org.eclipse.ui.edit.paste", Text::paste);
        text.addListener(SWT.Dispose, e -> service.deactivateHandlers(active));
    }

    private static void add(IHandlerService service, List<IHandlerActivation> out, Text text, Expression when, String command, Consumer<Text> action) {
        out.add(service.activateHandler(command, new AbstractHandler() {
            @Override
            public Object execute(ExecutionEvent event) {
                if (!text.isDisposed()) {
                    action.accept(text);
                }
                return null;
            }
        }, when));
    }
}
