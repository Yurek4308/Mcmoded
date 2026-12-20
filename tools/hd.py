"""Draws the 32x and 64x versions of all textures, in the right order. Run it from the root of the project after resources.py."""
import glob
import os
import runpy

parts = sorted(os.path.basename(path)[:-3] for path in glob.glob('tools/hd_part_*.py'))
for script in ('hd_base', 'hd_items', 'hd_blocks', 'hd_entity_gui', *parts):
    runpy.run_path(f'tools/{script}.py', run_name='__main__')
