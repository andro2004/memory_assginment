package com.example.memory_assginment;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

/**
 * Memory Allocation Simulator — Segmentation
 * Supports First Fit and Best Fit allocation algorithms.
 * OS regions = dark gray | Holes = light gray | Processes = user-chosen color
 *
 * Compile:  javac MemorySimulator.java
 * Run:      java  MemorySimulator
 */
public class MemorySimulator extends JFrame {

    // ─── Block Types ────────────────────────────────────────────────────────────
    static final int OS    = 0;   // reserved / not usable
    static final int FREE  = 1;   // hole (allocatable)
    static final int ALLOC = 2;   // allocated to a process segment

    // ─── Data Classes ───────────────────────────────────────────────────────────

    static class Block {
        int    start, size, type;
        String proc, seg;
        Color  color;

        Block(int start, int size, int type, Color color) {
            this.start = start; this.size = size; this.type = type; this.color = color;
        }

        /** Exclusive end address */
        int end() { return start + size; }

        /** Deep-copy with new start/size but same type/color/proc/seg */
        Block copyWith(int s, int sz) {
            Block nb = new Block(s, sz, type, color);
            nb.proc = proc; nb.seg = seg;
            return nb;
        }
    }

    static class Segment {
        String name;
        int    size, base;

        Segment(String n, int s) { name = n; size = s; base = -1; }
    }

    static class Process {
        String        name;
        Color         color;
        List<Segment> segs = new ArrayList<>();

        Process(String n, Color c) { name = n; color = c; }
    }

    // ─── Application State ──────────────────────────────────────────────────────
    int                        totalMem = 0;
    boolean                    inited   = false;
    List<Block>                mem      = new ArrayList<>();
    Map<String, Process>       procs    = new LinkedHashMap<>();

    // ─── UI Components ──────────────────────────────────────────────────────────
    JTextField        tfMem      = new JTextField("1024", 6);
    JTextField        tfHStart   = new JTextField(5);
    JTextField        tfHSize    = new JTextField(5);
    JTextField        tfPName    = new JTextField(6);
    Color             picked     = new Color(70, 130, 180);
    JButton           btnPick    = new JButton("Pick Color");
    JSpinner          spNSegs    = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
    JPanel            segInputs  = new JPanel();
    List<JTextField[]>segFields  = new ArrayList<>();
    JComboBox<String> cbMethod   = new JComboBox<>(new String[]{"First Fit", "Best Fit"});
    JComboBox<String> cbDealloc  = new JComboBox<>();
    JTextArea         log        = new JTextArea(8, 30);
    JPanel            segTables  = new JPanel();
    MemView           memView;

    // ─── Entry Point ────────────────────────────────────────────────────────────

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MemorySimulator().setVisible(true));
    }

    // ─── Constructor ────────────────────────────────────────────────────────────

    MemorySimulator() {
        super("Memory Allocation — Segmentation");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1150, 800);
        setLayout(new BorderLayout(6, 6));
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(8, 8, 8, 8));
        buildUI();
    }

    // ─── UI Construction ────────────────────────────────────────────────────────

    void buildUI() {

        /* ── LEFT: control panels ───────────────────────────────────────── */
        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setPreferredSize(new Dimension(345, 0));

        // 1. Initialize memory
        JPanel p1 = flow(lbl("Total size:"), tfMem, btn("Initialize", e -> doInit()));
        left.add(titled(p1, "1 — Initialize Memory", 58));

        // 2. Add holes
        JPanel p2 = flow(lbl("Start:"), tfHStart, lbl("Size:"), tfHSize,
                btn("Add Hole", e -> doAddHole()));
        left.add(titled(p2, "2 — Add Hole (free region)", 58));

        // 3. Add & allocate process
        JPanel p3 = new JPanel();
        p3.setLayout(new BoxLayout(p3, BoxLayout.Y_AXIS));
        p3.setBorder(BorderFactory.createTitledBorder("3 — Add & Allocate Process"));

        JPanel r1 = flow(lbl("Name:"), tfPName, lbl("Color:"));
        btnPick.setBackground(picked);
        btnPick.addActionListener(e -> {
            Color c = JColorChooser.showDialog(this, "Pick Process Color", picked);
            if (c != null) { picked = c; btnPick.setBackground(c); }
        });
        r1.add(btnPick);
        p3.add(r1);

        JPanel r2 = flow(lbl("# Segments:"), spNSegs, btn("Build Inputs", e -> buildSegInputs()));
        p3.add(r2);

        segInputs.setLayout(new BoxLayout(segInputs, BoxLayout.Y_AXIS));
        JScrollPane segScroll = new JScrollPane(segInputs);
        segScroll.setPreferredSize(new Dimension(320, 110));
        segScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));
        p3.add(segScroll);

        p3.add(flow(lbl("Method:"), cbMethod, btn("Allocate", e -> doAllocate())));
        p3.setMaximumSize(new Dimension(Integer.MAX_VALUE, 260));
        left.add(p3);
        left.add(Box.createRigidArea(new Dimension(0, 6)));

        // 4. Deallocate
        JPanel p4 = flow(cbDealloc, btn("Deallocate", e -> doDealloc()));
        left.add(titled(p4, "4 — Deallocate Process", 58));

        left.add(Box.createVerticalGlue());
        add(left, BorderLayout.WEST);

        /* ── CENTER: memory map ─────────────────────────────────────────── */
        memView = new MemView();
        JScrollPane memScroll = new JScrollPane(memView);
        memScroll.setPreferredSize(new Dimension(170, 0));
        memScroll.setBorder(BorderFactory.createTitledBorder("Memory Map"));
        add(memScroll, BorderLayout.CENTER);

        /* ── RIGHT: segment tables + log ───────────────────────────────── */
        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.setPreferredSize(new Dimension(400, 0));

        segTables.setLayout(new BoxLayout(segTables, BoxLayout.Y_AXIS));
        JScrollPane stScroll = new JScrollPane(segTables);
        stScroll.setBorder(BorderFactory.createTitledBorder("Segment Tables"));

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(log);
        logScroll.setBorder(BorderFactory.createTitledBorder("Log"));
        logScroll.setPreferredSize(new Dimension(0, 200));

        right.add(stScroll, BorderLayout.CENTER);
        right.add(logScroll, BorderLayout.SOUTH);
        add(right, BorderLayout.EAST);
    }

    /** Build name/size input rows for each segment. */
    void buildSegInputs() {
        segInputs.removeAll();
        segFields.clear();
        int n = (int) spNSegs.getValue();
        for (int i = 0; i < n; i++) {
            JTextField fn = new JTextField(6), fs = new JTextField(5);
            segInputs.add(flow(lbl("Seg " + (i + 1) + " Name:"), fn, lbl("Size:"), fs));
            segFields.add(new JTextField[]{fn, fs});
        }
        segInputs.revalidate();
        segInputs.repaint();
    }

    // ─── UI Helpers ─────────────────────────────────────────────────────────────

    JPanel flow(Object... comps) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 3));
        for (Object c : comps) if (c instanceof Component) p.add((Component) c);
        return p;
    }

    JPanel titled(JPanel content, String title, int maxH) {
        content.setBorder(BorderFactory.createTitledBorder(title));
        content.setMaximumSize(new Dimension(Integer.MAX_VALUE, maxH));
        return content;
    }

    JLabel  lbl(String t)                        { return new JLabel(t); }
    JButton btn(String t, ActionListener al)     { JButton b=new JButton(t); b.addActionListener(al); return b; }

    void appendLog(String msg) {
        log.append(msg + "\n");
        log.setCaretPosition(log.getDocument().getLength());
    }

    /** Repaints the memory view and rebuilds segment tables. */
    void refresh() {
        memView.repaint();

        segTables.removeAll();
        for (Process p : procs.values()) {
            // Header row
            JPanel grid = new JPanel(new GridLayout(p.segs.size() + 1, 3, 4, 3));
            grid.setBorder(BorderFactory.createTitledBorder(
                    BorderFactory.createLineBorder(p.color, 2), p.name));
            grid.add(boldLbl("Segment"));
            grid.add(boldLbl("Base"));
            grid.add(boldLbl("Limit (size)"));
            for (Segment s : p.segs) {
                grid.add(new JLabel("  " + s.name));
                grid.add(new JLabel(s.base < 0 ? "—" : String.valueOf(s.base)));
                grid.add(new JLabel(String.valueOf(s.size)));
            }
            segTables.add(grid);
            segTables.add(Box.createRigidArea(new Dimension(0, 6)));
        }
        segTables.revalidate();
        segTables.repaint();
    }

    JLabel boldLbl(String t) {
        JLabel l = new JLabel(t);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        return l;
    }

    // ─── Core Actions ───────────────────────────────────────────────────────────

    /** Step 1: initialise total memory as one big OS-reserved block. */
    void doInit() {
        int sz;
        try {
            sz = Integer.parseInt(tfMem.getText().trim());
            if (sz <= 0) throw new NumberFormatException();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Enter a valid positive integer for memory size.");
            return;
        }
        totalMem = sz;
        inited   = true;
        mem.clear();
        procs.clear();
        cbDealloc.removeAllItems();
        log.setText("");

        // Whole memory starts as OS-reserved (dark gray)
        mem.add(new Block(0, totalMem, OS, new Color(150, 150, 150)));
        appendLog("Memory initialised: " + totalMem + " units.");
        appendLog("All memory is OS-reserved. Add holes to define free regions.");
        refresh();
    }

    /** Step 2: carve a free hole out of the OS-reserved space. */
    void doAddHole() {
        if (!inited) { JOptionPane.showMessageDialog(this, "Initialise memory first."); return; }
        int s, sz;
        try {
            s  = Integer.parseInt(tfHStart.getText().trim());
            sz = Integer.parseInt(tfHSize.getText().trim());
            if (sz <= 0 || s < 0 || s + sz > totalMem) throw new NumberFormatException();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this,
                    "Invalid parameters. Start ≥ 0, Size > 0, and Start+Size ≤ " + totalMem);
            return;
        }

        // Reject if overlapping any existing hole or allocated segment
        int end = s + sz;
        for (Block b : mem) {
            if (b.type != OS && b.start < end && b.end() > s) {
                JOptionPane.showMessageDialog(this, "Hole overlaps with an existing hole or segment.");
                return;
            }
        }

        carve(s, sz, FREE, null, null, new Color(210, 210, 210));
        mergeFree();
        appendLog("Hole added: [" + s + " – " + end + ")  size=" + sz);
        refresh();
    }

    /** Step 3: parse process input, plan allocation, then commit. */
    void doAllocate() {
        if (!inited) { JOptionPane.showMessageDialog(this, "Initialise memory first."); return; }

        String pn = tfPName.getText().trim();
        if (pn.isEmpty())             { JOptionPane.showMessageDialog(this, "Enter a process name."); return; }
        if (procs.containsKey(pn))    { JOptionPane.showMessageDialog(this, "Process '" + pn + "' already allocated."); return; }
        if (segFields.isEmpty())      { JOptionPane.showMessageDialog(this, "Click 'Build Inputs' first."); return; }

        // Parse segments
        List<Segment> segs = new ArrayList<>();
        for (JTextField[] f : segFields) {
            String sn = f[0].getText().trim();
            int    ss;
            try { ss = Integer.parseInt(f[1].getText().trim()); if (ss <= 0) throw new NumberFormatException(); }
            catch (Exception e) { JOptionPane.showMessageDialog(this, "Invalid size for a segment."); return; }
            if (sn.isEmpty()) { JOptionPane.showMessageDialog(this, "Every segment needs a name."); return; }
            segs.add(new Segment(sn, ss));
        }

        boolean firstFit = cbMethod.getSelectedIndex() == 0;

        // ── Planning phase (no memory modified yet) ──────────────────────
        // freeBlocks snapshot + per-block remaining capacity
        List<Block> freeBlocks = new ArrayList<>();
        for (Block b : mem) if (b.type == FREE) freeBlocks.add(b);

        int[] avail = new int[freeBlocks.size()];
        for (int i = 0; i < freeBlocks.size(); i++) avail[i] = freeBlocks.get(i).size;

        // plan[i] = {blockIndex, offsetWithinBlock}
        int[][] plan = new int[segs.size()][2];
        boolean fits = true;

        for (int si = 0; si < segs.size(); si++) {
            int need = segs.get(si).size;
            int chosen = -1;

            if (firstFit) {
                for (int i = 0; i < freeBlocks.size(); i++)
                    if (avail[i] >= need) { chosen = i; break; }
            } else {                                              // best fit
                int bestWaste = Integer.MAX_VALUE;
                for (int i = 0; i < freeBlocks.size(); i++) {
                    int waste = avail[i] - need;
                    if (waste >= 0 && waste < bestWaste) { bestWaste = waste; chosen = i; }
                }
            }

            if (chosen < 0) { fits = false; break; }

            // Offset = how many bytes are already used from the front of this free block
            int usedOffset    = freeBlocks.get(chosen).size - avail[chosen];
            plan[si][0]       = chosen;
            plan[si][1]       = usedOffset;
            avail[chosen]    -= need;
        }

        if (!fits) {
            appendLog("FAILED: '" + pn + "' — not all segments fit in available holes.");
            JOptionPane.showMessageDialog(this,
                    "Process '" + pn + "' cannot be allocated.\nNot all segments fit in the available free space.");
            return;
        }

        // ── Commit phase ─────────────────────────────────────────────────
        Process proc = new Process(pn, picked);
        proc.segs.addAll(segs);

        for (int si = 0; si < segs.size(); si++) {
            Block fb = freeBlocks.get(plan[si][0]);
            segs.get(si).base = fb.start + plan[si][1];
            carve(segs.get(si).base, segs.get(si).size, ALLOC, pn, segs.get(si).name, picked);
        }

        procs.put(pn, proc);
        cbDealloc.addItem(pn);

        appendLog("Allocated '" + pn + "' using " + (firstFit ? "First" : "Best") + " Fit:");
        for (Segment s : segs)
            appendLog("  " + s.name + ":  base=" + s.base + ",  size=" + s.size + ",  limit=" + (s.base + s.size - 1));
        refresh();
    }

    /** Step 4: free all segments of a process and merge adjacent holes. */
    void doDealloc() {
        String pn = (String) cbDealloc.getSelectedItem();
        if (pn == null || !procs.containsKey(pn)) return;

        for (Block b : mem) {
            if (b.type == ALLOC && pn.equals(b.proc)) {
                b.type  = FREE;
                b.color = new Color(210, 210, 210);
                b.proc  = null;
                b.seg   = null;
            }
        }
        mergeFree();
        procs.remove(pn);
        cbDealloc.removeItem(pn);

        appendLog("Deallocated '" + pn + "'. Memory returned to free pool (holes merged where adjacent).");
        refresh();
    }

    // ─── Memory Management Primitives ───────────────────────────────────────────

    /**
     * Carves the region [start, start+size) out of whatever blocks currently
     * cover it, inserting a single new block of the requested type/colour.
     * Any block partially overlapping the region is split; its remnants keep
     * their original type/colour.
     */
    void carve(int start, int size, int type, String proc, String seg, Color color) {
        int end = start + size;
        List<Block> result = new ArrayList<>();

        for (Block b : mem) {
            if (b.end() <= start || b.start >= end) {
                result.add(b);                               // no overlap – keep
            } else {
                if (b.start < start)                         // left remnant
                    result.add(b.copyWith(b.start, start - b.start));
                if (b.end() > end)                           // right remnant
                    result.add(b.copyWith(end, b.end() - end));
            }
        }

        Block nb = new Block(start, size, type, color);
        nb.proc = proc;
        nb.seg  = seg;
        result.add(nb);
        result.sort(Comparator.comparingInt(bl -> bl.start));
        mem = result;
    }

    /**
     * Merges any two adjacent FREE blocks into one (implements the coalescing
     * that should happen after deallocation or hole addition).
     */
    void mergeFree() {
        mem.sort(Comparator.comparingInt(b -> b.start));
        List<Block> merged = new ArrayList<>();
        for (Block b : mem) {
            if (!merged.isEmpty()) {
                Block last = merged.get(merged.size() - 1);
                if (last.type == FREE && b.type == FREE && last.end() == b.start) {
                    last.size += b.size;     // coalesce
                    continue;
                }
            }
            merged.add(b);
        }
        mem = merged;
    }

    // ─── Memory Visualisation ───────────────────────────────────────────────────

    class MemView extends JPanel {

        static final int BAR_W = 100;   // width of the coloured memory bar
        static final int ADDR_W = 65;   // width of address labels on the right
        static final int MARGIN = 12;   // top/bottom margin in pixels

        MemView() {
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(BAR_W + ADDR_W + 20, 720));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            if (!inited) {
                g2.setColor(Color.GRAY);
                g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 12));
                g2.drawString("Initialise memory first.", MARGIN, 30);
                return;
            }

            int drawH = getHeight() - 2 * MARGIN;
            Font fLabel = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
            Font fAddr  = new Font(Font.SANS_SERIF, Font.PLAIN, 9);

            for (Block b : mem) {
                int y = MARGIN + (int) ((long) b.start * drawH / totalMem);
                int h = Math.max(2, (int) ((long) b.size * drawH / totalMem));

                // Fill
                g2.setColor(b.color);
                g2.fillRect(MARGIN, y, BAR_W, h);

                // Border
                g2.setColor(Color.DARK_GRAY);
                g2.drawRect(MARGIN, y, BAR_W, h);

                // Label inside the block (only if tall enough)
                if (h > 14) {
                    String lbl;
                    if      (b.type == OS)    lbl = "OS  [" + b.size + "]";
                    else if (b.type == FREE)  lbl = "Hole [" + b.size + "]";
                    else                      lbl = b.proc + " · " + b.seg + " [" + b.size + "]";

                    g2.setColor(contrastColor(b.color));
                    g2.setFont(fLabel);
                    g2.setClip(MARGIN + 2, y + 1, BAR_W - 4, h - 2);
                    g2.drawString(lbl, MARGIN + 4, y + h / 2 + 4);
                    g2.setClip(null);
                }

                // Start-address label to the right of the bar
                g2.setColor(Color.BLACK);
                g2.setFont(fAddr);
                g2.drawString(String.valueOf(b.start), MARGIN + BAR_W + 5, y + 9);
            }

            // End address at the very bottom
            g2.setFont(fAddr);
            g2.drawString(String.valueOf(totalMem), MARGIN + BAR_W + 5, MARGIN + drawH + 4);
        }

        /** Returns black or white depending on background brightness. */
        Color contrastColor(Color bg) {
            double lum = 0.299 * bg.getRed() + 0.587 * bg.getGreen() + 0.114 * bg.getBlue();
            return lum > 140 ? Color.BLACK : Color.WHITE;
        }
    }
}
