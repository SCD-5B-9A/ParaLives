package com.paralives.app.view.puzzles;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 3: "The Codebreaker".
 */
public class Puzzle3Dialog extends JDialog {
    public static final int SECRET_CODE = 537;

    private static final Color BG_DARK = new Color(11, 18, 32);
    private static final Color PANEL_BG = new Color(18, 30, 48);
    private static final Color FIELD_BG = new Color(9, 19, 33);
    private static final Color BORDER_LINE = new Color(42, 59, 82);
    private static final Color CYAN = new Color(101, 215, 232);
    private static final Color GOLD = new Color(244, 198, 106);
    private static final Color GREEN = new Color(139, 224, 176);
    private static final Color RED = new Color(255, 143, 154);
    private static final Color TEXT_LIGHT = new Color(237, 243, 251);
    private static final Color TEXT_MUTED = new Color(168, 183, 202);

    private final Runnable onSolved;
    private final JTextField text;

    public Puzzle3Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 03 - The Codebreaker", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");

        setResizable(false);
        setSize(860, 560);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        setLayout(new FlowLayout());

        text = new JTextField(20);
        add(text);

        JButton btnSubmit = new JButton("Submit");
        add(btnSubmit);

        btnSubmit.addActionListener(e -> attemptSubmit(text.getText()));

    }
    public void attemptSubmit(String ans){
        String clean = ans.trim();
        if(clean.length() == 3){
            if(clean.equals("972")){
                onSolved.run();
                dispose();
            }   
        }

    }

}
