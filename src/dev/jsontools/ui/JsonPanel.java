package dev.jsontools.ui;

import java.util.List;
import java.util.Set;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.action.IContributionManager;
import org.eclipse.jface.viewers.ITreeContentProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.SelectionChangedEvent;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.jface.viewers.TreeViewer;
import org.eclipse.jface.viewers.Viewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.data.DBDAttributeBinding;
import org.jkiss.dbeaver.model.data.DBDDisplayFormat;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetController;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetListener;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetPanel;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetPresentation;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetSelection;

import dev.jsontools.JsonTree;
import dev.jsontools.SqlDialect;
import dev.jsontools.SqlSnippets;

/** The "JSON" panel of the result set: tree of the current cell, search, copy path / SQL / value. */
public class JsonPanel implements IResultSetPanel, IResultSetListener {
    private IResultSetController controller;
    private Composite root;
    private TreeViewer viewer;
    private Text filter;
    private Label status;
    private JsonTree tree;
    private String column = "col";
    private SqlDialect dialect;
    private boolean active = true;
    private Job job;
    private int generation;

    @Override
    public Control createContents(IResultSetPresentation presentation, Composite parent) {
        controller = presentation.getController();
        root = new Composite(parent, SWT.NONE);
        root.setLayout(new GridLayout(5, false));
        filter = new Text(root, SWT.SEARCH | SWT.ICON_SEARCH | SWT.CANCEL);
        filter.setMessage("Find key or value, Enter");
        filter.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        filter.addListener(SWT.DefaultSelection, e -> find());
        button("Copy path", () -> copy(n -> n.path.toJsonPath()));
        button("Copy SQL", () -> copy(n -> dialect == null ? null : SqlDialect_extract(n)));
        button("Copy WHERE", () -> copy(n -> dialect == null || !n.isScalar() ? null : SqlSnippets.where(dialect, column, n)));
        button("Copy value", () -> copy(n -> n.isScalar() ? n.value : tree.pretty(n)));
        viewer = new TreeViewer(root, SWT.BORDER | SWT.FULL_SELECTION | SWT.SINGLE);
        viewer.getControl().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 5, 1));
        viewer.setContentProvider(new Content());
        viewer.setLabelProvider(new LabelProvider() {
            @Override
            public String getText(Object o) {
                JsonTree.Node n = (JsonTree.Node) o;
                String name = n.path.isRoot() ? "$" : n.label;
                switch (n.type) {
                    case OBJECT: return name + "  {" + n.children.size() + "}";
                    case ARRAY: return name + "  [" + n.children.size() + "]";
                    case STRING: return name + ": \"" + n.value + "\"";
                    default: return name + ": " + n.value;
                }
            }
        });
        viewer.addSelectionChangedListener(e -> updateStatus());
        status = new Label(root, SWT.NONE);
        status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 5, 1));
        controller.addListener(this);
        root.addListener(SWT.Dispose, e -> controller.removeListener(this));
        reload();
        return root;
    }

    private String SqlDialect_extract(JsonTree.Node n) {
        return dialect.extract(column, n.path, n.isScalar());
    }

    private void button(String text, Runnable r) {
        Button b = new Button(root, SWT.PUSH);
        b.setText(text);
        b.addListener(SWT.Selection, e -> r.run());
    }

    private void copy(java.util.function.Function<JsonTree.Node, String> f) {
        JsonTree.Node n = selected();
        if (n == null) {
            return;
        }
        String s = f.apply(n);
        if (s == null) {
            status.setText("Not available for this database or node");
            return;
        }
        Clipboard cb = new Clipboard(root.getDisplay());
        try {
            cb.setContents(new Object[] {s}, new Transfer[] {TextTransfer.getInstance()});
        } finally {
            cb.dispose();
        }
        status.setText("Copied: " + (s.length() > 120 ? s.substring(0, 120) + "..." : s));
    }

    private JsonTree.Node selected() {
        Object o = viewer.getStructuredSelection().getFirstElement();
        return (JsonTree.Node) o;
    }

    private void updateStatus() {
        JsonTree.Node n = selected();
        if (n != null) {
            status.setText(n.path.toJsonPath() + (dialect == null ? "" : "   " + dialect.name().toLowerCase()));
        }
    }

    private void find() {
        if (tree == null) {
            return;
        }
        List<JsonTree.Node> hits = tree.find(filter.getText());
        if (hits.isEmpty()) {
            status.setText("No matches");
            return;
        }
        Set<dev.jsontools.JsonPath> open = JsonTree.ancestorsOf(hits);
        expand(tree.root(), open);
        viewer.setSelection(new StructuredSelection(hits.get(0)), true);
        status.setText(hits.size() + " match(es)");
    }

    private void expand(JsonTree.Node n, Set<dev.jsontools.JsonPath> open) {
        if (open.contains(n.path)) {
            viewer.setExpandedState(n, true);
            n.children.forEach(c -> expand(c, open));
        }
    }

    /** Reads the focused cell and parses it off the UI thread. */
    private void reload() {
        if (root == null || root.isDisposed() || !active) {
            return;
        }
        String text = null;
        try {
            IResultSetSelection sel = controller.getSelection();
            List<DBDAttributeBinding> attrs = sel == null ? List.of() : sel.getSelectedAttributes().stream().toList();
            var row = controller.getCurrentRow();
            if (!attrs.isEmpty() && row != null) {
                DBDAttributeBinding b = attrs.get(0);
                Object v = controller.getModel().getCellValue(b, row);
                text = v == null ? null : b.getValueHandler().getValueDisplayString(b, v, DBDDisplayFormat.NATIVE);
                DBCExecutionContext ctx = controller.getExecutionContext();
                DBPDataSource ds = ctx == null ? null : ctx.getDataSource();
                column = ds == null ? b.getName() : DBUtils.getQuotedIdentifier(ds, b.getName());
                dialect = ds == null ? null : SqlDialect.fromName(ds.getContainer().getDriver().getName());
            }
        } catch (RuntimeException e) {
            text = null;
        }
        final String json = text;
        final int mine = ++generation;
        if (job != null) {
            job.cancel();
        }
        if (json == null) {
            viewer.setInput(null);
            status.setText("Select a JSON cell");
            return;
        }
        job = new Job("Parse JSON") {
            @Override
            protected org.eclipse.core.runtime.IStatus run(IProgressMonitor m) {
                JsonTree t = null;
                String err = null;
                try {
                    t = JsonTree.parse(json, JsonTree.DEFAULT_MAX_CHARS);
                } catch (RuntimeException e) {
                    err = e.getMessage() == null ? "Not JSON" : e.getMessage();
                }
                final JsonTree result = t;
                final String message = err;
                if (!root.isDisposed()) {
                    root.getDisplay().asyncExec(() -> {
                        if (root.isDisposed() || mine != generation) {
                            return;
                        }
                        tree = result;
                        viewer.setInput(result == null ? null : new JsonTree.Node[] {result.root()});
                        if (result != null) {
                            viewer.expandToLevel(2);
                            status.setText("");
                        } else {
                            status.setText("Not JSON: " + message);
                        }
                    });
                }
                return Status.OK_STATUS;
            }
        };
        job.setSystem(true);
        job.schedule();
    }

    private static final class Content implements ITreeContentProvider {
        @Override
        public Object[] getElements(Object input) {
            return input instanceof Object[] ? (Object[]) input : new Object[0];
        }

        @Override
        public Object[] getChildren(Object p) {
            return ((JsonTree.Node) p).children.toArray();
        }

        @Override
        public Object getParent(Object e) {
            return null;
        }

        @Override
        public boolean hasChildren(Object e) {
            return !((JsonTree.Node) e).children.isEmpty();
        }

        @Override
        public void inputChanged(Viewer v, Object o, Object n) {
        }
    }

    @Override public boolean isDirty() { return false; }
    @Override public void activatePanel() { active = true; reload(); }
    @Override public void deactivatePanel() { active = false; }
    @Override public void setFocus() { viewer.getControl().setFocus(); }
    @Override public void refresh(boolean force) { reload(); }
    @Override public boolean needsSeparator() { return false; }
    @Override public void contributeActions(IContributionManager manager) { }
    @Override public void handleResultSetLoad() { reload(); }
    @Override public void handleResultSetChange() { }
    @Override public void handleResultSetSelectionChange(SelectionChangedEvent event) { reload(); }
}
