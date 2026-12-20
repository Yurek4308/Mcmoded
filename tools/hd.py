"""Draws the 32x and 64x versions of all textures, in the right order. Run it from the root of the project after resources.py."""
import runpy

for script in ('hd_base', 'hd_items', 'hd_blocks', 'hd_entity_gui'):
    runpy.run_path(f'tools/{script}.py', run_name='__main__')
