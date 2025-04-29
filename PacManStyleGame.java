/** Project: Team Project
 * Purpose Details: Paceman Game
 * Course: IST 242
 * Author: Timothy Phan, Aidan Pustay, Rushita Patel, Shaan Patel, and Krish Patel
 * Date Developed: 04/24/2025
 * Last Date Changed: 04/29/2025
 * Rev: 1
 */

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.*;


// Class representing a Ghost in the game
class Ghost {
    BufferedImage sprite;
    int x, y, dir;
    int tileSize = 20;

    // Constructor loads sprite and initializes position/direction
    public Ghost(String name, String spritePath, int x, int y) {
        this.x = x;
        this.y = y;
        this.dir = (int)(Math.random() * 4); // Random start direction
        try {
            sprite = ImageIO.read(new File(spritePath));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Moves the ghost based on current direction and maze constraints
    public void move(int[][] maze) {
        int speed = 2;
        int nextX = x, nextY = y;

        // Calculate intended movement
        if (dir == 0) nextX -= speed;
        else if (dir == 1) nextX += speed;
        else if (dir == 2) nextY -= speed;
        else if (dir == 3) nextY += speed;

        // Check maze collision
        int row = (nextY + tileSize / 2) / tileSize;
        int col = (nextX + tileSize / 2) / tileSize;

        // Move only if not colliding with wall
        if (maze[row][col] == 0) {
            x = nextX;
            y = nextY;
        } else {
            // Pick new random direction if blocked
            dir = (int)(Math.random() * 4);
        }

        // At grid intersection, potentially change direction
        if (x % tileSize == 0 && y % tileSize == 0) {
            int[] possibleDirs = new int[4];
            int count = 0;

            // Check all valid directions from current tile
            if (maze[y / tileSize][(x - tileSize) / tileSize] == 0) possibleDirs[count++] = 0; // left
            if (maze[y / tileSize][(x + tileSize) / tileSize] == 0) possibleDirs[count++] = 1; // right
            if (maze[(y - tileSize) / tileSize][x / tileSize] == 0) possibleDirs[count++] = 2; // up
            if (maze[(y + tileSize) / tileSize][x / tileSize] == 0) possibleDirs[count++] = 3; // down

            if (count > 0) {
                dir = possibleDirs[(int)(Math.random() * count)];
            }
        }
    }

    // Draw the ghost, using different frame if scared
    public void draw(Graphics g, boolean scared) {
        int frame = scared ? 1 : 0;
        g.drawImage(sprite.getSubimage(frame * 16, 0, 16, 16), x, y, null);
    }
}

// Main Pac-Man game panel class
public class PacManStyleGame extends JPanel implements ActionListener, KeyListener {

    Timer timer;
    BufferedImage pacmanSprite;
    BufferedImage moneySprite;
    BufferedImage backgroundImage;
    int pacmanX = 20, pacmanY = 20;
    int pacmanDir = 0; // 0=left, 2=right, 4=up, 6=down
    int tileSize = 20;

    // Maze and dot map arrays
    int[][] maze = new int[23][23];
    int[][] dotMap = new int[23][23];

    int score = 0;
    int level = 1;
    int lives = 3;
    boolean scaredMode = false;
    int scaredTimer = 0;

    boolean inStartMenu = true;

    // Ghosts
    Ghost blinky, pinky, inky, clyde;

    // Constructor initializes game
    public PacManStyleGame() {
        setPreferredSize(new Dimension(460, 460));
        setBackground(Color.BLACK);
        setFocusable(true);
        addKeyListener(this);
        loadResources();
        loadMaze();
        initDots();

        // Initialize ghosts
        blinky = new Ghost("Blinky", "red ghost.png", 180, 180);
        pinky  = new Ghost("Pinky",  "pink ghost.png", 200, 180);
        inky   = new Ghost("Inky",   "blue ghost.png", 220, 180);
        clyde  = new Ghost("Clyde",  "orange ghost.png", 240, 180);

        timer = new Timer(40, this);
        timer.start();
        playSound(new File("start.wav"));
    }

    // Load Pac-Man sprite
    void loadResources() {
        try {
            pacmanSprite = ImageIO.read(new File("joe.png"));
            moneySprite = ImageIO.read(new File("moneystack.png"));
            backgroundImage = ImageIO.read(new File("citybackground.png"));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Build simple maze layout
    void loadMaze() {
        for (int i = 0; i < 23; i++) {
            maze[0][i] = 1;
            maze[22][i] = 1;
            maze[i][0] = 1;
            maze[i][22] = 1;
        }
        for (int i = 5; i < 18; i++) {
            maze[11][i] = 1;
        }
    }

    // Place money and power pellets
    void initDots() {
        for (int row = 0; row < 23; row++) {
            for (int col = 0; col < 23; col++) {
                dotMap[row][col] = 0; // Clear all first
            }
        }
        dotMap[5][5] = 1;
        dotMap[5][7] = 1;
        dotMap[5][9] = 1;
        dotMap[5][11] = 1;
        dotMap[5][13] = 1;
        dotMap[5][15] = 1;
        dotMap[5][17] = 1;
        dotMap[5][19] = 1;
        dotMap[5][21] = 1;


        // Or place power money (larger ones) using value 2
        dotMap[1][1] = 2;
        dotMap[21][21] = 2;

    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (!inStartMenu) {
            updateGame();
        }
        repaint();
    }

    // Game logic and movement update
    void updateGame() {
        int newX = pacmanX;
        int newY = pacmanY;

        // Move based on direction
        if (pacmanDir == 0) newX -= 3;
        else if (pacmanDir == 2) newX += 3;
        else if (pacmanDir == 4) newY -= 3;
        else if (pacmanDir == 6) newY += 3;

        // Check collision with maze
        int row = (newY + tileSize / 2) / tileSize;
        int col = (newX + tileSize / 2) / tileSize;

        if (maze[row][col] == 0) {
            pacmanX = newX;
            pacmanY = newY;
        }

        // Eat dot or power pellet
        row = (pacmanY + tileSize / 2) / tileSize;
        col = (pacmanX + tileSize / 2) / tileSize;

        if (dotMap[row][col] == 1) {
            dotMap[row][col] = 0;
            score += 10;
            playSound(new File("pacman_chomp.wav"));
        } else if (dotMap[row][col] == 2) {
            dotMap[row][col] = 0;
            score += 50;
            playSound(new File("pacman_chomp.wav"));
            scaredMode = true;
            scaredTimer = 500;
        }

        //alerts you that the scared mode is running out
        if (scaredMode) {
            scaredTimer--;
            if (scaredTimer == 200) {
                playSound(new File("tiktok2.wav"));
            }
            if (scaredTimer <= 0) {
                scaredMode = false;
            }
        }

        // Move ghosts
        blinky.move(maze);
        pinky.move(maze);
        inky.move(maze);
        clyde.move(maze);

        // Check for collisions
        checkCollision(blinky);
        checkCollision(pinky);
        checkCollision(inky);
        checkCollision(clyde);
    }

    // Handle collision with ghost
    void checkCollision(Ghost ghost) {
        Rectangle pacmanRect = new Rectangle(pacmanX, pacmanY, 16, 16);
        Rectangle ghostRect  = new Rectangle(ghost.x, ghost.y, 16, 16);

        if (pacmanRect.intersects(ghostRect)) {
            if (scaredMode) {
                // Eat ghost
                ghost.x = 180;
                ghost.y = 180;
                score += 200;
                playSound(new File("pacman_eatghost.wav"));
            } else {
                // Lose a life
                lives--;
                if (lives <= 0) {
                    playDeathSounds(new File("pacman_death1.wav"), new File("pacman_death2.wav"));
                    JOptionPane.showMessageDialog(this, "Game Over!\nMoney: $" + score);
                    System.exit(0);
                } else {
                    playDeathSounds(new File("pacman_death1.wav"), new File("pacman_death2.wav"));
                    pacmanX = 20;
                    pacmanY = 20;
                }
            }
        }
    }

    // Draw the game
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (backgroundImage != null) {
            g.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), null);
        }

        if (inStartMenu) {
            // Title screen
            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 36));
            String title = "Cops vs. Robbers";
            int titleWidth = g.getFontMetrics().stringWidth(title);
            g.drawString(title, (getWidth() - titleWidth) / 2, getHeight() / 2 - 50);

            g.setFont(new Font("Arial", Font.BOLD, 18));
            String prompt = "Press ENTER to start";
            int promptWidth = g.getFontMetrics().stringWidth(prompt);
            g.drawString(prompt, (getWidth() - promptWidth) / 2, getHeight() / 2);
            return;
        }

        // Draw maze walls
        for (int row = 0; row < maze.length; row++) {
            for (int col = 0; col < maze[0].length; col++) {
                if (maze[row][col] == 1) {
                    g.setColor(Color.BLUE);
                    g.fillRect(col * tileSize, row * tileSize, tileSize, tileSize);
                }
            }
        }

        // Draw dots and power pellets
        for (int row = 0; row < dotMap.length; row++) {
            for (int col = 0; col < dotMap[0].length; col++) {
                int x = col * tileSize;
                int y = row * tileSize;

                if (dotMap[row][col] == 1) {
                    g.drawImage(moneySprite, x + 2, y + 2, 16, 16, null); // Adjust positioning/size if needed
                }
                else if (dotMap[row][col] == 2) {
                    g.setColor(Color.WHITE);
                    g.fillOval(x + 4, y + 4, 12, 12);
                }
            }
        }

        // Draw Pac-Man
        int frame = 0;
        if (pacmanDir == 0) frame = 1;
        else if (pacmanDir == 2) frame = 3;
        else if (pacmanDir == 4) frame = 5;
        else if (pacmanDir == 6) frame = 7;
        g.drawImage(pacmanSprite, pacmanX, pacmanY, null);

        // Draw ghosts
        blinky.draw(g, scaredMode);
        pinky.draw(g, scaredMode);
        inky.draw(g, scaredMode);
        clyde.draw(g, scaredMode);

        // Draw HUD
        g.setColor(Color.YELLOW);
        g.setFont(new Font("Arial", Font.BOLD, 14));
        g.drawString("Money: $" + score, 10, 15);

        String levelText = "Level: " + level;
        int levelTextWidth = g.getFontMetrics().stringWidth(levelText);
        g.drawString(levelText, (getWidth() - levelTextWidth) / 2, 15);

        String livesText = "Lives: " + lives;
        int livesTextWidth = g.getFontMetrics().stringWidth(livesText);
        g.drawString(livesText, getWidth() - livesTextWidth - 10, 15);
    }

    // Handle key presses
    @Override
    public void keyPressed(KeyEvent e) {
        if (inStartMenu && e.getKeyCode() == KeyEvent.VK_ENTER) {
            inStartMenu = false;
        } else {
            int key = e.getKeyCode();
            if (key == KeyEvent.VK_LEFT) pacmanDir = 0;
            if (key == KeyEvent.VK_RIGHT) pacmanDir = 2;
            if (key == KeyEvent.VK_UP) pacmanDir = 4;
            if (key == KeyEvent.VK_DOWN) pacmanDir = 6;
        }
    }

    public void keyReleased(KeyEvent e) {}
    public void keyTyped(KeyEvent e) {}

    // Play a short sound in a separate thread
    private void playSound(File soundFile) {
        new Thread(() -> {
            try {
                Clip clip = AudioSystem.getClip();
                clip.open(AudioSystem.getAudioInputStream(soundFile));
                clip.start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // Play two death sounds sequentially
    private void playDeathSounds(File firstSound, File secondSound) {
        new Thread(() -> {
            try {
                Clip clip1 = AudioSystem.getClip();
                clip1.open(AudioSystem.getAudioInputStream(firstSound));
                clip1.start();
                Thread.sleep(clip1.getMicrosecondLength() / 1000);

                Clip clip2 = AudioSystem.getClip();
                clip2.open(AudioSystem.getAudioInputStream(secondSound));
                clip2.start();
                Thread.sleep(clip2.getMicrosecondLength() / 1000);

            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // Main method to launch the game window
    public static void main(String[] args) {
        JFrame frame = new JFrame("PacMan Game");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.add(new PacManStyleGame());
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}
