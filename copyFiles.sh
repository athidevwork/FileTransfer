#!/bin/bash

# Define the number of directories and files per directory
NUM_DIRS=10
NUM_FILES_PER_DIR=5
BASE_DIR="banks/reports"

# Create the base directory if it doesn't exist
mkdir -p "$BASE_DIR"

echo "Creating $NUM_DIRS directories and $NUM_FILES_PER_DIR files each in $BASE_DIR/..."

# Loop to create directories
for i in $(seq 1 $NUM_DIRS); do
    DIR_NAME="$BASE_DIR/bank$i"
    mkdir -p "$DIR_NAME"
    echo "Created directory: $DIR_NAME"

    # Loop to create files within each directory
    for j in $(seq 1 $NUM_FILES_PER_DIR); do
        FILE_NAME="$DIR_NAME/file_$j.txt"
        # Generate random content (size between 1KB and 10KB) and write to file
        head -c $(( ( RANDOM % 10 + 1 ) * 1024 )) /dev/urandom > "$FILE_NAME"
        echo "  Created file: $FILE_NAME"
    done
done
echo "Done."
