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
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.ToolBar;
import org.eclipse.swt.widgets.ToolItem;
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
        GridLayout layout = new GridLayout(2, false);
        layout.marginWidth = 4;
        layout.marginHeight = 4;
        root.setLayout(layout);
        filter = new Text(root, SWT.SEARCH | SWT.ICON_SEARCH | SWT.CANCEL);
        filter.setMessage("Find key or value, Enter");
        filter.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        filter.addListener(SWT.DefaultSelection, e -> find());
        EditKeys.install(filter);
        copyBar();
        viewer = new TreeViewer(root, SWT.BORDER | SWT.FULL_SELECTION | SWT.SINGLE);
        viewer.getControl().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
        viewer.getControl().setMenu(copyMenu(viewer.getControl()));
        viewer.getControl().addListener(SWT.KeyDown, e -> {
            if (e.keyCode == 'c' && (e.stateMask & SWT.MOD1) != 0) {
                copy(n -> n.isScalar() ? n.value : tree.pretty(n));
            }
        });
        viewer.setContentProvider(new Content());
        viewer.setLabelProvider(new LabelProvider() {
            @Override
            public String getText(Object o) {
                if (o instanceof Chunk c) {
                    return "[" + c.from() + " \u2026 " + (c.to() - 1) + "]";
                }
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
        status = new Label(root, SWT.WRAP);
        GridData sd = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
        sd.widthHint = 100; // wrap to the panel width instead of being cut off
        status.setLayoutData(sd);
        controller.addListener(this);
        root.addListener(SWT.Dispose, e -> controller.removeListener(this));
        reload();
        return root;
    }

    private String SqlDialect_extract(JsonTree.Node n) {
        return dialect.extract(column, n.path, n.isScalar());
    }

    /** One main action (copy the path of the selected node) and a drop-down with the other copy forms. */
    private void copyBar() {
        ToolBar bar = new ToolBar(root, SWT.FLAT);
        ToolItem item = new ToolItem(bar, SWT.DROP_DOWN);
        item.setText("Copy path");
        item.setToolTipText("Copy the path of the selected node (arrow: more forms)");
        Menu menu = copyMenu(bar);
        bar.addListener(SWT.Dispose, e -> menu.dispose()); // a Menu(Control) hangs off the shell, not the toolbar
        item.addListener(SWT.Selection, e -> {
            if (e.detail == SWT.ARROW) {
                Rectangle r = item.getBounds();
                menu.setLocation(bar.toDisplay(r.x, r.y + r.height));
                menu.setVisible(true);
            } else {
                copy(n -> n.path.toJsonPath());
            }
        });
    }

    private Menu copyMenu(Control parent) {
        Menu m = new Menu(parent);
        menuItem(m, "Copy Path", () -> copy(n -> n.path.toJsonPath()));
        menuItem(m, "Copy Value", () -> copy(n -> n.isScalar() ? n.value : tree.pretty(n)));
        new MenuItem(m, SWT.SEPARATOR);
        MenuItem sql = menuItem(m, "Copy as SQL Expression", () -> copy(n -> dialect == null ? null : SqlDialect_extract(n)));
        MenuItem where = menuItem(m, "Copy as WHERE Filter", () -> copy(n -> dialect == null || !n.isScalar() ? null : SqlSnippets.where(dialect, column, n)));
        m.addListener(SWT.Show, e -> {
            JsonTree.Node n = selected();
            sql.setEnabled(n != null && dialect != null);
            where.setEnabled(n != null && dialect != null && n.isScalar());
        });
        return m;
    }

    private static MenuItem menuItem(Menu m, String text, Runnable r) {
        MenuItem mi = new MenuItem(m, SWT.PUSH);
        mi.setText(text);
        mi.addListener(SWT.Selection, e -> r.run());
        return mi;
    }

    private void copy(java.util.function.Function<JsonTree.Node, String> f) {
        JsonTree.Node n = selected();
        if (n == null) {
            return;
        }
        String s = f.apply(n);
        if (s == null) {
            say("Not available for this database or node");
            return;
        }
        Clipboard cb = new Clipboard(root.getDisplay());
        try {
            cb.setContents(new Object[] {s}, new Transfer[] {TextTransfer.getInstance()});
        } finally {
            cb.dispose();
        }
        say("Copied: " + (s.length() > 120 ? s.substring(0, 120) + "..." : s));
    }

    /** Short explanation and the next step; the parser's own wording stays in the tooltip. */
    static String friendly(String parserMessage) {
        String m = parserMessage == null ? "" : parserMessage;
        if (m.equals("empty")) {
            return "The cell is empty";
        }
        if (m.startsWith("too large")) {
            return "Too large to show";
        }
        return "The cell is not valid JSON";
    }

    private JsonTree.Node selected() {
        Object o = viewer.getStructuredSelection().getFirstElement();
        return o instanceof JsonTree.Node n ? n : null;
    }

    /** Status line: wraps to the panel width; the tooltip holds the full text (and a hint when given). */
    private void say(String text) {
        say(text, null);
    }

    private void say(String text, String hint) {
        if (status.isDisposed()) {
            return;
        }
        status.setText(text);
        status.setToolTipText(hint == null ? (text.isEmpty() ? null : text) : text + "\n" + hint);
        status.getParent().layout();
    }

    private void updateStatus() {
        JsonTree.Node n = selected();
        if (n != null) {
            say(n.path.toJsonPath() + (dialect == null ? "" : "   " + dialect.name().toLowerCase()));
        }
    }

    private void resetFind() {
        hits = List.of();
        lastQuery = "";
        hitAt = -1;
    }

    private String lastQuery = "";
    private List<JsonTree.Node> hits = List.of();
    private int hitAt = -1;

    /** Enter finds the first match; Enter again with the same text goes to the next one, and wraps around. */
    private void find() {
        if (tree == null) {
            return;
        }
        String q = filter.getText();
        if (!q.equals(lastQuery) || hits.isEmpty()) {
            lastQuery = q;
            hits = tree.find(q);
            hitAt = -1;
            if (hits.isEmpty()) {
                say("No matches");
                return;
            }
            Set<dev.jsontools.JsonPath> open = JsonTree.ancestorsOf(hits.subList(0, Math.min(hits.size(), 100))); // expanding every hit's path would build every row
            expand(tree.root(), open);
        }
        hitAt = (hitAt + 1) % hits.size();
        JsonTree.Node hit = hits.get(hitAt);
        if (hitAt >= 100) {
            expand(tree.root(), JsonTree.ancestorsOf(List.of(hit)));
        }
        viewer.setSelection(new StructuredSelection(hit), true);
        say("Match " + (hitAt + 1) + " of " + hits.size() + "  " + hit.path.toJsonPath(), "Enter: next match");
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
        if (!org.eclipse.core.runtime.preferences.InstanceScope.INSTANCE.getNode("dev.jsontools.dbeaver").getBoolean("enabled", true)) {
            tree = null;
            resetFind();
            viewer.setInput(null);
            say("JSON Tools is switched off in Preferences > Platypus");
            return;
        }
        String text = null;
        String none = "Select a JSON cell";
        try {
            IResultSetSelection sel = controller.getSelection();
            List<DBDAttributeBinding> attrs = sel == null ? List.of() : sel.getSelectedAttributes().stream().toList();
            var row = controller.getCurrentRow();
            if (!attrs.isEmpty() && row != null) {
                DBDAttributeBinding b = attrs.get(0);
                Object v = controller.getModel().getCellValue(b, row);
                if (v == null) {
                    none = "The cell is NULL";
                }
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
            resetFind();
            tree = null; // a stale tree would let Find select nodes that are no longer shown
            viewer.setInput(null);
            say(none);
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
                        resetFind();
                        viewer.setInput(result == null ? null : new JsonTree.Node[] {result.root()});
                        if (result != null) {
                            viewer.expandToLevel(result.root().children.size() > CHUNK ? 1 : 2);
                            say("");
                        } else {
                            say(friendly(message), message);
                        }
                    });
                }
                return Status.OK_STATUS;
            }
        };
        job.setSystem(true);
        job.schedule();
    }

    /** Containers with more children than this are shown in groups: an SWT tree builds every row it shows (60000 rows took 23 s). */
    static final int CHUNK = 500;

    /** A range of the children of a big object or array. */
    record Chunk(JsonTree.Node parent, int from, int to) {
    }

    static final class Content implements ITreeContentProvider {
        private JsonTree.Node root;

        @Override
        public Object[] getElements(Object input) {
            return input instanceof Object[] ? (Object[]) input : new Object[0];
        }

        @Override
        public Object[] getChildren(Object p) {
            if (p instanceof Chunk c) {
                return c.parent().children.subList(c.from(), c.to()).toArray();
            }
            JsonTree.Node n = (JsonTree.Node) p;
            if (n.children.size() <= CHUNK) {
                return n.children.toArray();
            }
            List<Chunk> chunks = new java.util.ArrayList<>();
            for (int i = 0; i < n.children.size(); i += CHUNK) {
                chunks.add(new Chunk(n, i, Math.min(i + CHUNK, n.children.size())));
            }
            return chunks.toArray();
        }

        @Override
        public Object getParent(Object e) {
            if (e instanceof Chunk c) {
                return c.parent();
            }
            JsonTree.Node n = (JsonTree.Node) e;
            if (root == null || n.path.isRoot()) {
                return null;
            }
            JsonTree.Node parent = root;
            List<Object> segs = n.path.segments();
            for (int i = 0; i < segs.size() - 1 && parent != null; i++) {
                parent = child(parent, segs.get(i));
            }
            if (parent == null || parent.children.size() <= CHUNK) {
                return parent;
            }
            int at = parent.children.indexOf(n);
            int from = at / CHUNK * CHUNK;
            return new Chunk(parent, from, Math.min(from + CHUNK, parent.children.size()));
        }

        private static JsonTree.Node child(JsonTree.Node p, Object segment) {
            if (segment instanceof Integer i) {
                return i < p.children.size() ? p.children.get(i) : null;
            }
            for (JsonTree.Node c : p.children) {
                if (c.label.equals(segment)) {
                    return c;
                }
            }
            return null;
        }

        @Override
        public boolean hasChildren(Object e) {
            return e instanceof Chunk || !((JsonTree.Node) e).children.isEmpty();
        }

        @Override
        public void inputChanged(Viewer v, Object o, Object n) {
            root = n instanceof Object[] a && a.length > 0 ? (JsonTree.Node) a[0] : null;
        }
    }

    @Override public boolean isDirty() { return false; }
    @Override public void activatePanel() { active = true; reload(); }
    @Override public void deactivatePanel() { active = false; }
    @Override public void setFocus() { viewer.getControl().setFocus(); }
    @Override public void refresh(boolean force) { reload(); }
    @Override public boolean needsSeparator() { return false; }
    @Override public void contributeActions(IContributionManager manager) {
        manager.add(new org.eclipse.jface.action.Action("Report issue...") {
            @Override public void run() { ReportIssue.open(); }
        });
    }
    @Override public void handleResultSetLoad() { reload(); }
    @Override public void handleResultSetChange() { }
    @Override public void handleResultSetSelectionChange(SelectionChangedEvent event) { reload(); }
}
