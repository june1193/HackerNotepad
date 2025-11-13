package com.entropy.hackernotepad;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.DefaultCaret;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.KeyEvent;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Clipboard;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.event.AWTEventListener;
import java.util.prefs.Preferences;
import javax.swing.undo.UndoManager;

public class HackerNotepad extends JFrame {
	private final JTextArea textArea;
	private File currentFile;
	private boolean textDirty = false;
	private Point dragOffset = null;
	private final Preferences prefs = Preferences.userNodeForPackage(HackerNotepad.class);
	private JButton minimizeButton;
	private JButton closeButton;
	private JLabel titleLabel;
	private UndoManager undoManager = new UndoManager();

	private static final Color BACKGROUND_COLOR = Color.BLACK;
	private static final Color NEON_GREEN = new Color(0x39FF14);
	private static final int WINDOW_BORDER_THICKNESS = 1;
	// Resize configuration
	private static final int RESIZE_MARGIN_TOP = 2;
	private static final int RESIZE_MARGIN_LEFT_RIGHT = 3;
	private static final int RESIZE_MARGIN_BOTTOM = 3;

	// Resize state
	private boolean resizingFrame = false;
	private int resizeMask = 0; // 1=left,2=right,4=top,8=bottom
	private Rectangle resizeStartBounds;
	private Point resizePressOnScreen;
	private AWTEventListener cursorEventListener;

	public HackerNotepad() {
		super("해커 메모장");
		setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		// Use custom undecorated window to allow neon title bar and buttons
		setUndecorated(true);
		setMinimumSize(new Dimension(1, 1));

		// Global UI hints for dark look
		UIManager.put("Panel.background", BACKGROUND_COLOR);
		UIManager.put("ScrollPane.background", BACKGROUND_COLOR);
		UIManager.put("Menu.background", BACKGROUND_COLOR);
		UIManager.put("Menu.foreground", NEON_GREEN);
		UIManager.put("MenuItem.background", BACKGROUND_COLOR);
		UIManager.put("MenuItem.foreground", NEON_GREEN);
		UIManager.put("MenuBar.background", BACKGROUND_COLOR);
		UIManager.put("MenuBar.foreground", NEON_GREEN);
		UIManager.put("OptionPane.background", BACKGROUND_COLOR);
		UIManager.put("OptionPane.messageForeground", NEON_GREEN);
		UIManager.put("Button.background", BACKGROUND_COLOR);
		UIManager.put("Button.foreground", NEON_GREEN);
		UIManager.put("Button.select", NEON_GREEN);
		UIManager.put("PopupMenu.background", BACKGROUND_COLOR);
		UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(NEON_GREEN));
		UIManager.put("Separator.foreground", NEON_GREEN);
		UIManager.put("Separator.background", BACKGROUND_COLOR);
		// Menu selection/accelerator colors
		UIManager.put("Menu.selectionBackground", NEON_GREEN);
		UIManager.put("Menu.selectionForeground", BACKGROUND_COLOR);
		UIManager.put("MenuItem.selectionBackground", NEON_GREEN);
		UIManager.put("MenuItem.selectionForeground", BACKGROUND_COLOR);
		UIManager.put("MenuItem.acceleratorForeground", NEON_GREEN);
		UIManager.put("MenuItem.acceleratorSelectionForeground", BACKGROUND_COLOR);
		// Scrollbar colors (Basic/Metal LAF keys)
		UIManager.put("ScrollBar.background", BACKGROUND_COLOR);
		UIManager.put("ScrollBar.foreground", NEON_GREEN);
		UIManager.put("ScrollBar.track", BACKGROUND_COLOR);
		UIManager.put("ScrollBar.trackHighlight", NEON_GREEN);
		UIManager.put("ScrollBar.thumb", NEON_GREEN);
		UIManager.put("ScrollBar.thumbDarkShadow", NEON_GREEN.darker());
		UIManager.put("ScrollBar.thumbShadow", NEON_GREEN);
		UIManager.put("ScrollBar.thumbHighlight", NEON_GREEN);

		// Text Area
		textArea = new JTextArea();
		textArea.setBackground(BACKGROUND_COLOR);
		textArea.setForeground(NEON_GREEN);
		textArea.setCaretColor(NEON_GREEN);
		textArea.setSelectedTextColor(BACKGROUND_COLOR);
		textArea.setSelectionColor(NEON_GREEN);
		textArea.setLineWrap(true);
		textArea.setWrapStyleWord(true);
		((DefaultCaret) textArea.getCaret()).setBlinkRate(500);

		// Undo/Redo support
		textArea.getDocument().addUndoableEditListener(undoManager);
		KeyStroke undoKey = KeyStroke.getKeyStroke(KeyEvent.VK_Z, Toolkit.getDefaultToolkit().getMenuShortcutKeyMask());
		KeyStroke redoKey = KeyStroke.getKeyStroke(KeyEvent.VK_Y, Toolkit.getDefaultToolkit().getMenuShortcutKeyMask());
		textArea.getInputMap(JComponent.WHEN_FOCUSED).put(undoKey, "hackernotepad.undo");
		textArea.getActionMap().put("hackernotepad.undo", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				if (undoManager.canUndo()) undoManager.undo();
			}
		});
		textArea.getInputMap(JComponent.WHEN_FOCUSED).put(redoKey, "hackernotepad.redo");
		textArea.getActionMap().put("hackernotepad.redo", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				if (undoManager.canRedo()) undoManager.redo();
			}
		});

		// Track modifications to prompt on exit
		textArea.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				textDirty = true;
				refreshTitleBar();
				setTitle(getDisplayFileName());
			}
			@Override
			public void removeUpdate(DocumentEvent e) {
				textDirty = true;
				refreshTitleBar();
				setTitle(getDisplayFileName());
			}
			@Override
			public void changedUpdate(DocumentEvent e) {
				textDirty = true;
				refreshTitleBar();
				setTitle(getDisplayFileName());
			}
		});

		// Try to load embedded font, fallback to Monospaced
		Font editorFont = loadDungGeunMoFont(18f);
		if (editorFont == null) {
			editorFont = new Font(Font.MONOSPACED, Font.PLAIN, 18);
		}
		textArea.setFont(editorFont);

		// Scroll Pane (provides scrollbar)
		JScrollPane scrollPane = new JScrollPane(textArea);
		scrollPane.getViewport().setBackground(BACKGROUND_COLOR);
		scrollPane.setBorder(BorderFactory.createEmptyBorder());
		installNeonScrollBars(scrollPane);

		// Top container: custom title bar + menu bar
		JComponent topContainer = createTopContainerWithMenu();

		// Root container with neon border
		JPanel rootContainer = new JPanel(new BorderLayout());
		rootContainer.setBackground(BACKGROUND_COLOR);
		rootContainer.setBorder(BorderFactory.createLineBorder(NEON_GREEN, WINDOW_BORDER_THICKNESS));
		rootContainer.add(topContainer, BorderLayout.NORTH);
		rootContainer.add(scrollPane, BorderLayout.CENTER);
		setContentPane(rootContainer);

		// Install edge glass pane for resize
		installEdgeGlassPane();
		// Ensure cursor resets when leaving edge zones (even when glass doesn't receive events)
		setupCursorMonitor();

		// Load previous window size/position or set default tall rectangle
		loadWindowBounds();

		// Intercept window close to ask for saving changes
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				handleAttemptExit();
			}
			@Override
			public void windowClosed(WindowEvent e) {
				saveWindowBounds();
				if (cursorEventListener != null) {
					Toolkit.getDefaultToolkit().removeAWTEventListener(cursorEventListener);
				}
			}
		});
	}

	private void installEdgeGlassPane() {
		JComponent glass = new EdgeGlassPane();
		setGlassPane(glass);
		glass.setVisible(true);
	}

	private class EdgeGlassPane extends JComponent {
		EdgeGlassPane() {
			setOpaque(false);
			MouseAdapter handler = new MouseAdapter() {
				@Override
				public void mouseMoved(MouseEvent e) {
					Point screen = e.getLocationOnScreen();
					int m = computeMask(e.getX(), e.getY(), getSize(), screen);
					Cursor c = cursorForMask(m);
					setCursor(c);
					setGlobalCursor(c);
				}
				@Override
				public void mousePressed(MouseEvent e) {
					Point screen = e.getLocationOnScreen();
					int m = computeMask(e.getX(), e.getY(), getSize(), screen);
					if (m != 0) {
						resizingFrame = true;
						resizeMask = m;
						resizeStartBounds = HackerNotepad.this.getBounds();
						resizePressOnScreen = screen;
						e.consume();
					}
				}
				@Override
				public void mouseDragged(MouseEvent e) {
					if (!resizingFrame) return;
					Point screen = e.getLocationOnScreen();
					int dx = screen.x - resizePressOnScreen.x;
					int dy = screen.y - resizePressOnScreen.y;

					int newX = resizeStartBounds.x;
					int newY = resizeStartBounds.y;
					int newW = resizeStartBounds.width;
					int newH = resizeStartBounds.height;

					Dimension min = HackerNotepad.this.getMinimumSize();

					// Right edge
					if ((resizeMask & 2) != 0) {
						int candidateW = resizeStartBounds.width + dx;
						if (candidateW < min.width) candidateW = min.width;
						newW = candidateW;
					}
					// Bottom edge
					if ((resizeMask & 8) != 0) {
						int candidateH = resizeStartBounds.height + dy;
						if (candidateH < min.height) candidateH = min.height;
						newH = candidateH;
					}

					HackerNotepad.this.setBounds(newX, newY, newW, newH);
					e.consume();
				}
				@Override
				public void mouseReleased(MouseEvent e) {
					if (resizingFrame) {
						resizingFrame = false;
						resizeMask = 0;
						setCursor(Cursor.getDefaultCursor());
						setGlobalCursor(Cursor.getDefaultCursor());
					}
				}
			};
			addMouseMotionListener(handler);
			addMouseListener(handler);
		}

		@Override
		public boolean contains(int x, int y) {
			Point screen = SwingUtilities.convertPoint(this, new Point(x, y), null);
			int m = computeMask(x, y, getSize(), screen);
			return m != 0 || resizingFrame;
		}
	}

	private int computeMask(int x, int y, Dimension size, Point screenPoint) {
		// Disable left edge resizing
		boolean left = false;
		boolean right = x >= size.width - RESIZE_MARGIN_LEFT_RIGHT;
		// Disable top edge resizing
		boolean top = false;
		boolean bottom = y >= size.height - RESIZE_MARGIN_BOTTOM;
		int m = 0;
		if (left) m |= 1;
		if (right) m |= 2;
		if (top) m |= 4;
		if (bottom) m |= 8;
		return m;
	}

	private void setupCursorMonitor() {
		cursorEventListener = event -> {
			if (!(event instanceof MouseEvent)) return;
			MouseEvent me = (MouseEvent) event;
			if (me.getID() != MouseEvent.MOUSE_MOVED) return;
			// Only apply within this window bounds
			Point screen = me.getLocationOnScreen();
			if (!isPointInsideThisWindow(screen)) return;
			Point loc = getLocationOnScreen();
			int relX = screen.x - loc.x;
			int relY = screen.y - loc.y;
			Dimension size = getSize();
			int m = computeMask(relX, relY, size, screen);
			setGlobalCursor(cursorForMask(m));
		};
		Toolkit.getDefaultToolkit().addAWTEventListener(
			cursorEventListener,
			AWTEvent.MOUSE_MOTION_EVENT_MASK
		);
	}

	private boolean isPointInsideThisWindow(Point screenPoint) {
		try {
			Point loc = getLocationOnScreen();
			Dimension size = getSize();
			return new Rectangle(loc, size).contains(screenPoint);
		} catch (IllegalComponentStateException ex) {
			return false;
		}
	}

	private boolean isOverTitleButtons(Point screenPoint) {
		if (closeButton != null && closeButton.isShowing()) {
			Point p = new Point(screenPoint);
			SwingUtilities.convertPointFromScreen(p, closeButton);
			if (new Rectangle(0, 0, closeButton.getWidth(), closeButton.getHeight()).contains(p)) {
				return true;
			}
		}
		if (minimizeButton != null && minimizeButton.isShowing()) {
			Point p = new Point(screenPoint);
			SwingUtilities.convertPointFromScreen(p, minimizeButton);
			if (new Rectangle(0, 0, minimizeButton.getWidth(), minimizeButton.getHeight()).contains(p)) {
				return true;
			}
		}
		return false;
	}

	private void setGlobalCursor(Cursor c) {
		setCursor(c);
		JRootPane rp = getRootPane();
		if (rp != null) rp.setCursor(c);
		Component lp = getLayeredPane();
		if (lp != null) lp.setCursor(c);
		Container cp = getContentPane();
		if (cp != null) cp.setCursor(c);
		Component gp = getGlassPane();
		if (gp != null) gp.setCursor(c);
	}

	private Cursor cursorForMask(int m) {
		switch (m) {
			case 1|4: return Cursor.getPredefinedCursor(Cursor.NW_RESIZE_CURSOR);
			case 2|4: return Cursor.getPredefinedCursor(Cursor.NE_RESIZE_CURSOR);
			case 1|8: return Cursor.getPredefinedCursor(Cursor.SW_RESIZE_CURSOR);
			case 2|8: return Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR);
			case 1:   return Cursor.getPredefinedCursor(Cursor.W_RESIZE_CURSOR);
			case 2:   return Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR);
			case 4:   return Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR);
			case 8:   return Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR);
			default:  return Cursor.getDefaultCursor();
		}
	}

	private JMenuBar createMenuBar() {
		JMenuBar menuBar = new JMenuBar();
		menuBar.setBackground(BACKGROUND_COLOR);
		menuBar.setForeground(NEON_GREEN);
		menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, NEON_GREEN));
		menuBar.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));

		// 파일 메뉴
		JMenu fileMenu = new JMenu("파일");
		fileMenu.setForeground(NEON_GREEN);
		fileMenu.setBackground(BACKGROUND_COLOR);

		// 새 창
		JMenuItem newWindowItem = new JMenuItem(new AbstractAction("새창") {
			@Override
			public void actionPerformed(ActionEvent e) {
				SwingUtilities.invokeLater(() -> {
					HackerNotepad app = new HackerNotepad();
					app.setVisible(true);
				});
			}
		});
		styleMenuItem(newWindowItem);
		newWindowItem.setAccelerator(KeyStroke.getKeyStroke(
			KeyEvent.VK_N,
			Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()
		));
		fileMenu.add(newWindowItem);

		// 열기
		JMenuItem openItem = new JMenuItem(new AbstractAction("열기") {
			@Override
			public void actionPerformed(ActionEvent e) {
				performOpen();
			}
		});
		styleMenuItem(openItem);
		openItem.setAccelerator(KeyStroke.getKeyStroke(
			KeyEvent.VK_O,
			Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()
		));
		fileMenu.add(openItem);

		// 저장
		JMenuItem saveItem = new JMenuItem(new AbstractAction("저장") {
			@Override
			public void actionPerformed(ActionEvent e) {
				performSave();
			}
		});
		styleMenuItem(saveItem);
		saveItem.setAccelerator(KeyStroke.getKeyStroke(
			KeyEvent.VK_S,
			Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()
		));
		fileMenu.add(saveItem);

		// 다른 이름으로 저장
		JMenuItem saveAsItem = new JMenuItem(new AbstractAction("다른 이름으로 저장") {
			@Override
			public void actionPerformed(ActionEvent e) {
				performSaveAs();
			}
		});
		styleMenuItem(saveAsItem);
		saveAsItem.setAccelerator(KeyStroke.getKeyStroke(
			KeyEvent.VK_S,
			Toolkit.getDefaultToolkit().getMenuShortcutKeyMask() | KeyEvent.SHIFT_MASK
		));
		fileMenu.add(saveAsItem);

		menuBar.add(fileMenu);

		// 편집 메뉴
		JMenu editMenu = new JMenu("편집");
		editMenu.setForeground(NEON_GREEN);
		editMenu.setBackground(BACKGROUND_COLOR);

		JMenuItem copyPathItem = new JMenuItem(new AbstractAction("경로복사") {
			@Override
			public void actionPerformed(ActionEvent e) {
				copyCurrentPathToClipboard();
			}
		});
		styleMenuItem(copyPathItem);
		editMenu.add(copyPathItem);

		menuBar.add(editMenu);

		// 서식 메뉴
		JMenu formatMenu = new JMenu("서식");
		formatMenu.setForeground(NEON_GREEN);
		formatMenu.setBackground(BACKGROUND_COLOR);

		JMenuItem fontItem = new JMenuItem(new AbstractAction("글꼴") {
			@Override
			public void actionPerformed(ActionEvent e) {
				showFontSizeDialog();
			}
		});
		styleMenuItem(fontItem);
		formatMenu.add(fontItem);

		menuBar.add(formatMenu);

		// 도움말 메뉴
		JMenu helpMenu = new JMenu("도움말");
		helpMenu.setForeground(NEON_GREEN);
		helpMenu.setBackground(BACKGROUND_COLOR);

		JMenuItem aboutItem = new JMenuItem(new AbstractAction("메모장 정보") {
			@Override
			public void actionPerformed(ActionEvent e) {
				showAboutDialog();
			}
		});
		styleMenuItem(aboutItem);
		helpMenu.add(aboutItem);

		menuBar.add(helpMenu);

		return menuBar;
	}

	private void loadWindowBounds() {
		int defaultW = 600;
		int defaultH = 900;
		int w = Math.max(100, prefs.getInt("window.w", defaultW));
		int h = Math.max(100, prefs.getInt("window.h", defaultH));
		setSize(new Dimension(w, h));

		int x = prefs.getInt("window.x", Integer.MIN_VALUE);
		int y = prefs.getInt("window.y", Integer.MIN_VALUE);
		if (x == Integer.MIN_VALUE || y == Integer.MIN_VALUE) {
			setLocationRelativeTo(null);
		} else {
			setLocation(x, y);
			ensureOnScreen();
		}
	}

	private void saveWindowBounds() {
		Rectangle b = getBounds();
		if (b.width > 0 && b.height > 0) {
			prefs.putInt("window.x", b.x);
			prefs.putInt("window.y", b.y);
			prefs.putInt("window.w", b.width);
			prefs.putInt("window.h", b.height);
		}
	}

	private void ensureOnScreen() {
		Rectangle screen = getGraphicsConfiguration().getBounds();
		Rectangle b = getBounds();
		int nx = Math.max(screen.x, Math.min(b.x, screen.x + screen.width - 100));
		int ny = Math.max(screen.y, Math.min(b.y, screen.y + screen.height - 100));
		setLocation(nx, ny);
	}

	private void styleMenuItem(JMenuItem item) {
		item.setForeground(NEON_GREEN);
		item.setBackground(BACKGROUND_COLOR);
	}

	private void copyCurrentPathToClipboard() {
		if (currentFile == null) {
			JOptionPane.showMessageDialog(
				this,
				"아직 저장되지 않은 파일입니다.",
				"경로복사",
				JOptionPane.INFORMATION_MESSAGE
			);
			return;
		}
		String path = currentFile.getAbsolutePath();
		Clipboard cb = Toolkit.getDefaultToolkit().getSystemClipboard();
		cb.setContents(new StringSelection(path), null);
		// Optional toast
		JOptionPane.showMessageDialog(
			this,
			"경로가 클립보드에 복사되었습니다:\n" + path,
			"경로복사",
			JOptionPane.INFORMATION_MESSAGE
		);
	}

	private JComponent createTopContainerWithMenu() {
		JPanel container = new JPanel();
		container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));
		container.setBackground(BACKGROUND_COLOR);

		JPanel titleBar = createTitleBar();
		JMenuBar menuBar = createMenuBar();
		menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, NEON_GREEN));

		// Allow dragging from menu bar as well
		addDragHandlers(menuBar);

		container.add(titleBar);
		container.add(menuBar);
		// Explicit divider between menu area and editor
		container.add(createDivider());
		return container;
	}

	private JComponent createDivider() {
		JSeparator sep = new JSeparator(SwingConstants.HORIZONTAL);
		sep.setForeground(NEON_GREEN);
		sep.setBackground(BACKGROUND_COLOR);
		sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
		sep.setPreferredSize(new Dimension(1, 1));
		sep.setMinimumSize(new Dimension(1, 1));
		return sep;
	}

	private JPanel createTitleBar() {
		JPanel titleBar = new JPanel(new BorderLayout());
		titleBar.setBackground(BACKGROUND_COLOR);
		titleBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, NEON_GREEN));

		titleLabel = new JLabel(" " + getDisplayFileName());
		titleLabel.setForeground(NEON_GREEN);
		titleLabel.setBackground(BACKGROUND_COLOR);
		Font titleFont = loadDungGeunMoFont(16f);
		if (titleFont == null) {
			titleFont = new Font(Font.MONOSPACED, Font.PLAIN, 16);
		}
		titleLabel.setFont(titleFont);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
		buttons.setOpaque(true);
		buttons.setBackground(BACKGROUND_COLOR);

		minimizeButton = new JButton("—");
		styleTitleButton(minimizeButton);
		minimizeButton.addActionListener(e -> setState(Frame.ICONIFIED));

		closeButton = new JButton("×");
		styleTitleButton(closeButton);
		closeButton.addActionListener(e -> handleAttemptExit());

		buttons.add(minimizeButton);
		buttons.add(closeButton);

		titleBar.add(titleLabel, BorderLayout.WEST);
		titleBar.add(buttons, BorderLayout.EAST);

		addDragHandlers(titleBar);
		addDragHandlers(titleLabel);
		return titleBar;
	}

	private void styleTitleButton(JButton button) {
		button.setForeground(BACKGROUND_COLOR);
		button.setBackground(NEON_GREEN);
		button.setFocusPainted(false);
		button.setBorder(BorderFactory.createLineBorder(NEON_GREEN));
		button.setOpaque(true);
		button.setPreferredSize(new Dimension(28, 22));
	}

	private String getDisplayFileName() {
		String name = (currentFile != null) ? currentFile.getName() : "(새 파일)";
		return (textDirty ? "*" : "") + name;
	}

	private void refreshTitleBar() {
		if (titleLabel != null) {
			titleLabel.setText(" " + getDisplayFileName());
		}
	}

	private void addDragHandlers(Component c) {
		c.addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				dragOffset = e.getPoint();
				SwingUtilities.convertPointToScreen(dragOffset, e.getComponent());
			}
		});
		c.addMouseMotionListener(new MouseAdapter() {
			@Override
			public void mouseDragged(MouseEvent e) {
				if (dragOffset == null) return;
				Point current = e.getLocationOnScreen();
				// Top-left corner of the window should move to current - (pressScreen - windowLocationOnPress)
				// Simpler: compute delta relative to the component's on-screen position at press time
				Point windowLoc = getLocationOnScreen();
				Point pressScreen = dragOffset;
				int dx = current.x - pressScreen.x;
				int dy = current.y - pressScreen.y;
				setLocation(windowLoc.x + dx, windowLoc.y + dy);
				dragOffset = current;
			}
		});
	}

	private boolean performSave() {
		try {
			if (currentFile == null) {
				JFileChooser chooser = new JFileChooser();
				chooser.setDialogTitle("저장");
				chooser.setFileFilter(new FileNameExtensionFilter("텍스트 파일 (*.txt)", "txt"));
				int result = chooser.showSaveDialog(this);
				if (result != JFileChooser.APPROVE_OPTION) {
					return false;
				}
				File chosen = chooser.getSelectedFile();
				if (!chosen.getName().toLowerCase().endsWith(".txt")) {
					chosen = new File(chosen.getParentFile(), chosen.getName() + ".txt");
				}
				currentFile = chosen;
			}

			try (Writer writer = new OutputStreamWriter(new FileOutputStream(currentFile), StandardCharsets.UTF_8)) {
				writer.write(textArea.getText());
			}
			setTitle(getDisplayFileName());
			refreshTitleBar();
			textDirty = false;
			return true;
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(
				this,
				"파일 저장 중 오류가 발생했습니다:\n" + ex.getMessage(),
				"오류",
				JOptionPane.ERROR_MESSAGE
			);
			return false;
		}
	}

	private boolean performSaveAs() {
		try {
			JFileChooser chooser = new JFileChooser();
			chooser.setDialogTitle("다른 이름으로 저장");
			chooser.setFileFilter(new FileNameExtensionFilter("텍스트 파일 (*.txt)", "txt"));
			int result = chooser.showSaveDialog(this);
			if (result != JFileChooser.APPROVE_OPTION) {
				return false;
			}
			File chosen = chooser.getSelectedFile();
			if (!chosen.getName().toLowerCase().endsWith(".txt")) {
				chosen = new File(chosen.getParentFile(), chosen.getName() + ".txt");
			}
			currentFile = chosen;

			try (Writer writer = new OutputStreamWriter(new FileOutputStream(currentFile), StandardCharsets.UTF_8)) {
				writer.write(textArea.getText());
			}
			setTitle(getDisplayFileName());
			refreshTitleBar();
			textDirty = false;
			return true;
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(
				this,
				"파일 저장 중 오류가 발생했습니다:\n" + ex.getMessage(),
				"오류",
				JOptionPane.ERROR_MESSAGE
			);
			return false;
		}
	}

	private void performOpen() {
		// Optional: prompt to save current changes
		if (textDirty) {
			String[] options = {"저장", "저장하지 않음", "취소"};
			int choice = JOptionPane.showOptionDialog(
				this,
				"현재 내용을 저장하시겠습니까?",
				"열기",
				JOptionPane.DEFAULT_OPTION,
				JOptionPane.QUESTION_MESSAGE,
				null,
				options,
				options[0]
			);
			if (choice == 0) { // 저장
				if (!performSave()) {
					return;
				}
			} else if (choice == 2 || choice == JOptionPane.CLOSED_OPTION) { // 취소
				return;
			}
		}

		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("열기");
		chooser.setFileFilter(new FileNameExtensionFilter("텍스트 파일 (*.txt)", "txt"));
		int result = chooser.showOpenDialog(this);
		if (result != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File chosen = chooser.getSelectedFile();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(chosen), StandardCharsets.UTF_8))) {
			StringBuilder sb = new StringBuilder();
			String line;
			while ((line = reader.readLine()) != null) {
				sb.append(line).append('\n');
			}
			textArea.setText(sb.toString());
			textArea.setCaretPosition(0);
			undoManager.discardAllEdits();
			currentFile = chosen;
			setTitle(getDisplayFileName());
			refreshTitleBar();
			textDirty = false;
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(
				this,
				"파일 열기 중 오류가 발생했습니다:\n" + ex.getMessage(),
				"오류",
				JOptionPane.ERROR_MESSAGE
			);
		}
	}

	private void showFontSizeDialog() {
		int currentSize = textArea.getFont().getSize();
		SpinnerNumberModel model = new SpinnerNumberModel(currentSize, 8, 96, 1);
		JSpinner spinner = new JSpinner(model);
		spinner.setForeground(NEON_GREEN);
		spinner.setBackground(BACKGROUND_COLOR);
		((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setForeground(NEON_GREEN);
		((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setBackground(BACKGROUND_COLOR);

		int result = JOptionPane.showConfirmDialog(
			this,
			spinner,
			"글자 크기",
			JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE
		);
		if (result == JOptionPane.OK_OPTION) {
			int newSize = (Integer) spinner.getValue();
			Font newFont = textArea.getFont().deriveFont((float) newSize);
			textArea.setFont(newFont);
		}
	}

	private void showAboutDialog() {
		JOptionPane.showMessageDialog(
			this,
			"Hacker memo V1.0",
			"메모장 정보",
			JOptionPane.INFORMATION_MESSAGE
		);
	}

	private Font loadDungGeunMoFont(float size) {
		// Try resource inside JAR: /fonts/DungGeunMo.ttf (added by build.gradle jar { from('.') into 'fonts' })
		try (InputStream in = HackerNotepad.class.getResourceAsStream("/fonts/DungGeunMo.ttf")) {
			if (in != null) {
				Font base = Font.createFont(Font.TRUETYPE_FONT, in);
				GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(base);
				return base.deriveFont(size);
			}
		} catch (FontFormatException | IOException ignored) {
			// fallback below
		}

		// Fallback: try current working directory (dev runs)
		File local = new File("DungGeunMo.ttf");
		if (local.isFile()) {
			try (InputStream in = new FileInputStream(local)) {
				Font base = Font.createFont(Font.TRUETYPE_FONT, in);
				GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(base);
				return base.deriveFont(size);
			} catch (FontFormatException | IOException ignored) {
				// final fallback below
			}
		}

		return null;
	}

	private void installNeonScrollBars(JScrollPane scrollPane) {
		ScrollbarStyler style = new ScrollbarStyler();
		style.applyTo(scrollPane.getVerticalScrollBar());
		style.applyTo(scrollPane.getHorizontalScrollBar());
	}

	private class ScrollbarStyler {
		private final int thicknessVertical = 8;   // right scrollbar width
		private final int thicknessHorizontal = 10; // bottom scrollbar height (unchanged)
		void applyTo(JScrollBar bar) {
			if (bar == null) return;
			bar.setUnitIncrement(16);
			bar.setBackground(BACKGROUND_COLOR);
			bar.setForeground(NEON_GREEN);
			if (bar.getOrientation() == Adjustable.VERTICAL) {
				bar.setPreferredSize(new Dimension(thicknessVertical, thicknessVertical));
			} else {
				bar.setPreferredSize(new Dimension(thicknessHorizontal, thicknessHorizontal));
			}
			bar.setUI(new BasicScrollBarUI() {
				@Override
				protected void configureScrollBarColors() {
					this.thumbColor = NEON_GREEN;
					this.trackColor = BACKGROUND_COLOR;
				}
				@Override
				protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
					g.setColor(BACKGROUND_COLOR);
					g.fillRect(trackBounds.x, trackBounds.y, trackBounds.width, trackBounds.height);
				}
				@Override
				protected void paintThumb(Graphics g, JComponent c, Rectangle thumbBounds) {
					if (!c.isEnabled() || thumbBounds.width <= 0 || thumbBounds.height <= 0) return;
					Graphics2D g2 = (Graphics2D) g.create();
					g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g2.setColor(NEON_GREEN);
					int arc = 6;
					g2.fillRoundRect(thumbBounds.x, thumbBounds.y, thumbBounds.width, thumbBounds.height, arc, arc);
					g2.dispose();
				}
				@Override
				protected JButton createDecreaseButton(int orientation) {
					return zeroButton();
				}
				@Override
				protected JButton createIncreaseButton(int orientation) {
					return zeroButton();
				}
				private JButton zeroButton() {
					JButton b = new JButton();
					b.setPreferredSize(new Dimension(0, 0));
					b.setMinimumSize(new Dimension(0, 0));
					b.setMaximumSize(new Dimension(0, 0));
					return b;
				}
			});
		}
	}

	private void handleAttemptExit() {
		if (!textDirty) {
			dispose();
			return;
		}
		String path = (currentFile != null) ? currentFile.getAbsolutePath() : "(새 파일)";
		String message = "변경 내용을 [" + path + "] 에 저장하시겠습니까?";
		String[] options = {"저장", "저장없이 종료"};
		int choice = JOptionPane.showOptionDialog(
			this,
			message,
			"저장",
			JOptionPane.DEFAULT_OPTION,
			JOptionPane.QUESTION_MESSAGE,
			null,
			options,
			options[0]
		);
		if (choice == 0) { // 저장
			if (performSave()) {
				dispose();
			}
		} else if (choice == 1) { // 저장없이 종료
			dispose();
		} // else: dialog closed -> do nothing
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			HackerNotepad app = new HackerNotepad();
			app.setVisible(true);
		});
	}
}


