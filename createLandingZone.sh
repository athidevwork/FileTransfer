#!/bin/bash

# Define the parent directory and file names
PARENT_DIR="landingzone/banks/reports"

# List of directories to create
DIRS=("bank1" "bank2" "bank3" "bank4" "bank5" "bank6" "bank7" "bank8" "bank9" "bank10", "bank11")

# Create the parent directory first (the -p option prevents errors if it already exists)
mkdir -p "$PARENT_DIR"

# Navigate into the parent directory
cd "$PARENT_DIR" || exit

# Loop through each directory name
for dir in "${DIRS[@]}"; do
    mkdir -p "$dir" # Create the subdirectory
    echo "Created directory: $PARENT_DIR/$dir"
done

