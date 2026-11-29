"""Regression tests inject the actual old atlas defect and malformed resources."""
from pathlib import Path
import json
import unittest
from check_pack import validate

class PackRegression(unittest.TestCase):
    def setUp(self):
        source = Path(__file__).resolve().parents[1] / 'source'
        self.files = {p.relative_to(source).as_posix():p.read_bytes() for p in source.rglob('*') if p.is_file()}
    def edit(self, name, change):
        obj = json.loads(self.files[name]); change(obj)
        self.files[name] = json.dumps(obj).encode()
    def test_current_pack(self): validate(self.files)
    def test_old_model_folder_is_not_in_item_atlas(self):
        self.edit('assets/poldersmp/models/item/torso.json',lambda m:m['textures'].update(armor='poldersmp:model/jade'))
        with self.assertRaisesRegex(ValueError,"outside Minecraft's item atlas"): validate(self.files)
    def test_missing_texture(self):
        self.files.pop('assets/poldersmp/textures/item/sovereign/gold.png')
        with self.assertRaisesRegex(ValueError,'Missing resource'): validate(self.files)
    def test_unknown_texture_variable(self):
        self.edit('assets/poldersmp/models/item/torso.json',lambda m:m['elements'][0]['faces']['north'].update(texture='#typo'))
        with self.assertRaisesRegex(ValueError,'Unresolved texture variable'): validate(self.files)
    def test_animation_overflow(self):
        self.edit('assets/poldersmp/textures/item/sovereign/aether.png.mcmeta',lambda m:m['animation'].update(frames=[8]))
        with self.assertRaisesRegex(ValueError,'frame outside'): validate(self.files)
    def test_model_bounds(self):
        self.edit('assets/poldersmp/models/item/wing.json',lambda m:m['elements'][0].update(to=[50,16,10]))
        with self.assertRaisesRegex(ValueError,'model bounds'): validate(self.files)
    def test_oversized_hud(self):
        self.edit('assets/poldersmp/font/cinematic.json',lambda m:m['providers'][0].update(height=64,ascent=25))
        with self.assertRaisesRegex(ValueError,'compact and raised'): validate(self.files)
    def test_single_wide_glyph_filtered_by_vanilla(self):
        self.edit('assets/poldersmp/font/cinematic.json',lambda m:m['providers'][0].update(chars=['\ue01c']))
        with self.assertRaisesRegex(ValueError,'advance exceeds vanilla title limit'): validate(self.files)

if __name__ == '__main__': unittest.main()
