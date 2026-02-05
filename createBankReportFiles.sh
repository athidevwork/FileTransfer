#!/bin/bash

# Define the parent directory and file names
PARENT_DIR="banks/reports"
FILES=("reports.pdf" "report.xml" "reports.json")

# List of directories to create
DIRS=("bank1" "bank2" "bank3" "bank4" "bank5" "bank6" "bank7" "bank8" "bank9" "bank10")

# Create the parent directory first (the -p option prevents errors if it already exists)
mkdir -p "$PARENT_DIR"

# Navigate into the parent directory
cd "$PARENT_DIR" || exit

# Loop through each directory name
for dir in "${DIRS[@]}"; do
    mkdir -p "$dir" # Create the subdirectory
    echo "Created directory: $PARENT_DIR/$dir"

    # Loop through each file name to create files inside the subdirectory
    for file in "${FILES[@]}"; do
        touch "$dir/$file" # Create an empty file
        echo "  Created file: $PARENT_DIR/$dir/$file"
    done
done

