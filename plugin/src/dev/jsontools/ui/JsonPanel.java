package dev.jsontools.ui;

import dev.jsontools.JsonPath;
import dev.jsontools.JsonTree;
import dev.jsontools.SqlDialect;
import dev.jsontools.SqlSnippets;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.action.IContributionManager;
import org.eclipse.jface.viewers.ITreeContentProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.SelectionChangedEvent;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.jface.viewers.TreeViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.jkiss.dbeaver.model.data.DBDAttributeBinding;
import org.jkiss.dbeaver.model.data.DBDDisplayFormat;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.dbeaver.ui.UIUtils;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetController;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetListener;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetPanel;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetPresentation;
import org.jkiss.dbeaver.ui.controls.resultset.IResultSetSelection;
import org.jkiss.dbeaver.ui.controls.resultset.ResultSetCellLocation;
import org.jkiss.dbeaver.ui.controls.resultset.ResultSetRow;

import java.util.List;
import java.util.Set;

/** "JSON Tree" panel: shows the selected cell as a tree, with search and copy of path, SQL and value. */
public class JsonPanel implements IResultSetPanel, IResultSetListener {
	private IResultSetController controller;
	private Composite root;
	private Label status;
	private Label pathLabel;
	private Text filter;
	private TreeViewer viewer;
	private Button copyPath, copySql, copyWhere, copyColumn, copyValue;
	private boolean active = true;
	private boolean stale;
	private Job job;
	private int generation;
	private JsonTree tree;
	private String column;
	private SqlDialect dialect;

	@Override
	public Control createContents(IResultSetPresentation presentation, Composite parent) {
		controller = presentation.getController();
		root = new Composite(parent, SWT.NONE);
		root.setLayout(new GridLayout(1, false));
		filter = new Text(root, SWT.SEARCH | SWT.ICON_SEARCH | SWT.ICON_CANCEL);
		filter.setMessage("Find key or value");
		filter.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
		filter.addModifyListener(e -> search());
		viewer = new TreeViewer(root, SWT.BORDER | SWT.SINGLE | SWT.FULL_SELECTION);
		viewer.getControl().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
		viewer.setContentProvider(new Content());
		viewer.setLabelProvider(new LabelProvider() {
			@Override
			public String getText(Object o) {
				JsonTree.Node n = (JsonTree.Node) o;
				return n.isScalar() ? n.label + ": " + n.value : n.label + "  " + n.value;
			}
		});
		viewer.addSelectionChangedListener(e -> nodeSelected());
		pathLabel = new Label(root, SWT.NONE);
		pathLabel.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
		Composite buttons = new Composite(root, SWT.NONE);
		buttons.setLayout(new GridLayout(5, false));
		buttons.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
		copyPath = button(buttons, "Path", "Copy JSONPath of the node", () -> JsonPanel.this.path().toJsonPath());
		copySql = button(buttons, "SQL", "Copy SQL expression for the node", () -> {
			JsonTree.Node n = selected();
			return dialect.extract(column, n.path, n.isScalar());
		});
		copyWhere = button(buttons, "WHERE", "Copy a row filter on this value", () -> SqlSnippets.where(dialect, column, selected()));
		copyColumn = button(buttons, "Column", "Copy a select-list column for this node", () -> SqlSnippets.selectColumn(dialect, column, selected()));
		copyValue = button(buttons, "Value", "Copy the value (formatted JSON for objects and arrays)", () -> {
			JsonTree.Node n = selected();
			return n.isScalar() ? n.value : tree.pretty(n);
		});
		status = new Label(root, SWT.NONE);
		status.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
		controller.addListener(this);
		root.addListener(SWT.Dispose, e -> {
			controller.removeListener(this);
			generation++;
			if (job != null) {
				job.cancel();
			}
		});
		updateButtons();
		return root;
	}

	private interface Text0 {
		String get();
	}

	private Button button(Composite parent, String label, String tip, Text0 text) {
		Button b = new Button(parent, SWT.PUSH);
		b.setText(label);
		b.setToolTipText(tip);
		b.addListener(SWT.Selection, e -> {
			try {
				UIUtils.setClipboardContents(b.getDisplay(), TextTransfer.getInstance(), text.get());
			} catch (RuntimeException ex) {
				status.setText("Cannot copy: " + ex.getMessage());
			}
		});
		return b;
	}

	private JsonTree.Node selected() {
		Object o = viewer.getStructuredSelection().getFirstElement();
		if (o == null) {
			throw new IllegalStateException("select a node");
		}
		return (JsonTree.Node) o;
	}

	private JsonPath path() {
		return selected().path;
	}

	private void nodeSelected() {
		Object o = viewer.getStructuredSelection().getFirstElement();
		pathLabel.setText(o == null ? "" : ((JsonTree.Node) o).path.toJsonPath());
		updateButtons();
	}

	private void updateButtons() {
		boolean node = viewer != null && !viewer.getStructuredSelection().isEmpty();
		boolean sql = node && dialect != null && column != null;
		boolean scalar = node && selected().isScalar();
		copyPath.setEnabled(node);
		copyValue.setEnabled(node);
		copySql.setEnabled(sql);
		copyColumn.setEnabled(sql);
		copyWhere.setEnabled(sql && scalar);
	}

	private void search() {
		if (tree == null) {
			return;
		}
		String q = filter.getText();
		List<JsonTree.Node> hits = tree.find(q);
		if (hits.isEmpty()) {
			status.setText(q.isEmpty() ? "" : "No matches");
			return;
		}
		status.setText(hits.size() + " match" + (hits.size() == 1 ? "" : "es"));
		Set<JsonPath> open = JsonTree.ancestorsOf(hits);
		viewer.getControl().setRedraw(false);
		try {
			expand(tree.root(), open);
			viewer.setSelection(new StructuredSelection(hits.get(0)), true);
		} finally {
			viewer.getControl().setRedraw(true);
		}
	}

	private void expand(JsonTree.Node n, Set<JsonPath> open) {
		if (open.contains(n.path)) {
			viewer.setExpandedState(n, true);
			for (JsonTree.Node c : n.children) {
				expand(c, open);
			}
		}
	}

	/** Reads the selected cell on the UI thread, then parses off it. */
	private void load() {
		if (root == null || root.isDisposed()) {
			return;
		}
		stale = false;
		generation++;
		final int gen = generation;
		if (job != null) {
			job.cancel();
		}
		tree = null;
		column = null;
		dialect = null;
		viewer.setInput(null);
		pathLabel.setText("");
		String text;
		try {
			text = currentValueText();
		} catch (RuntimeException e) {
			status.setText("Cannot read the value: " + e.getMessage());
			updateButtons();
			return;
		}
		if (text == null) {
			status.setText("Select a cell with a JSON value");
			updateButtons();
			return;
		}
		status.setText("Parsing...");
		final String json = text;
		job = new Job("Parse JSON value") {
			@Override
			protected IStatus run(IProgressMonitor monitor) {
				JsonTree parsed = null;
				String error = null;
				try {
					parsed = JsonTree.parse(json);
				} catch (IllegalArgumentException e) {
					error = e.getMessage();
				}
				final JsonTree result = parsed;
				final String err = error;
				if (!monitor.isCanceled() && !root.isDisposed()) {
					root.getDisplay().asyncExec(() -> show(gen, result, err));
				}
				return Status.OK_STATUS;
			}
		};
		job.setSystem(true);
		job.schedule();
	}

	private void show(int gen, JsonTree parsed, String error) {
		if (gen != generation || root.isDisposed()) {
			return;
		}
		if (parsed == null) {
			status.setText(error);
			updateButtons();
			return;
		}
		tree = parsed;
		status.setText("");
		viewer.setInput(new JsonTree.Node[] {parsed.root()});
		viewer.expandToLevel(2);
		viewer.setSelection(new StructuredSelection(parsed.root()));
		search();
	}

	/** Display text of the current cell, or null when there is no cell or it is empty. Also sets column and dialect. */
	private String currentValueText() {
		IResultSetSelection sel = controller.getSelection();
		Object first = sel.getFirstElement();
		DBDAttributeBinding attr = first == null ? null : sel.getElementAttribute(first);
		ResultSetRow row = first == null ? null : sel.getElementRow(first);
		if (attr == null || row == null) {
			return null;
		}
		Object value = controller.getModel().getCellValue(new ResultSetCellLocation(attr, row, sel.getElementRowIndexes(first), sel.getElementValuePath(first)));
		if (value == null) {
			return null;
		}
		String text = attr.getValueHandler().getValueDisplayString(attr, value, DBDDisplayFormat.NATIVE);
		DBSDataContainer container = controller.getContainer().getDataContainer();
		if (container != null && container.getDataSource() != null) {
			dialect = SqlDialect.fromName(container.getDataSource().getSQLDialect().getDialectName());
		}
		column = org.jkiss.dbeaver.model.DBUtils.getQuotedIdentifier(attr);
		return text;
	}

	private static final class Content implements ITreeContentProvider {
		@Override
		public Object[] getElements(Object input) {
			return input instanceof Object[] ? (Object[]) input : new Object[0];
		}

		@Override
		public Object[] getChildren(Object o) {
			return ((JsonTree.Node) o).children.toArray();
		}

		@Override
		public Object getParent(Object o) {
			return null;
		}

		@Override
		public boolean hasChildren(Object o) {
			return !((JsonTree.Node) o).children.isEmpty();
		}
	}

	@Override
	public boolean isDirty() {
		return false;
	}

	@Override
	public void activatePanel() {
		active = true;
		if (stale) {
			load();
		} else if (tree == null) {
			load();
		}
	}

	@Override
	public void deactivatePanel() {
		active = false;
	}

	@Override
	public void setFocus() {
		filter.setFocus();
	}

	@Override
	public void refresh(boolean force) {
		// driven by result set events
	}

	@Override
	public boolean needsSeparator() {
		return false;
	}

	@Override
	public void contributeActions(IContributionManager manager) {
		// own buttons
	}

	@Override
	public void handleResultSetLoad() {
		changed();
	}

	@Override
	public void handleResultSetChange() {
		// also fired when the grid only gains focus; selection changes drive the reload
	}

	@Override
	public void handleResultSetSelectionChange(SelectionChangedEvent event) {
		changed();
	}

	private void changed() {
		if (root == null || root.isDisposed()) {
			return;
		}
		if (active) {
			load();
		} else {
			stale = true;
		}
	}
}
