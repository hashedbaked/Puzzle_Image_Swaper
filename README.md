# Clue Puzzle Customizer

Replace the default Clue Scroll sliding-puzzle artwork with a custom static image or animated GIF.

## Description

Clue Puzzle Customizer is a RuneLite plugin that lets OSRS players personalize the sliding puzzles for supported clue locations.

The plugin:

- Uses a custom `.png`, `.jpg`, or `.gif`
- Supports a global image or separate images for individual puzzle profiles
- Preserves normal puzzle interactions
- Updates loaded images after configuration changes
- Restores RuneLite's default puzzle widgets when disabled or shut down
- Animates GIF frames while a supported puzzle is open

# Getting Started

## Supported Image Types
- PNG
- JPG/JPEG
- GIF

## Configuration
The plugin provides:

- A global image option
- Puzzle-specific image options
- Static-image and animated-GIF support
- Runtime image switching while RuneLite is open

Select an image through the plugin panel or RuneLite configuration panel. In profile-specific mode, a puzzle without a configured image falls back to the global image when available.

### Dependencies

- RuneLite client
- Windows 10/11, macOS, or Linux
- JDK 11 for developing or building the plugin

### Development

Clone the repository, open it in IntelliJ IDEA or another Gradle-compatible IDE, and run a RuneLite developer build from the project workflow.

## Authors
* **hashedbaked** - [@hashedbaked](https://github.com)

<!-- ## Version History
* **0.1**
    * Initial Release -->