"""Stock Dynamic Trees blocks a player can look at with Jade that stock ships no English name for (read from
dynamictrees-neoforge-1.21.1-1.7.2.jar trees/dynamictrees/). This pack names them, since language files merge
across packs; build_pack.py writes the names and verify.py checks them."""

# leaves_properties -> the tree its leaves read as
LEAVES = {'acacia': 'Acacia', 'azalea': 'Azalea', 'bare': 'Dead', 'birch': 'Birch', 'cherry': 'Cherry',
          'crimson': 'Crimson', 'dark_oak': 'Dark Oak', 'flowering_azalea': 'Flowering Azalea', 'jungle': 'Jungle',
          'jungle_undergrowth': 'Jungle', 'mangrove': 'Mangrove', 'oak': 'Oak', 'oak_undergrowth': 'Oak',
          'spruce': 'Spruce', 'warped': 'Warped'}
# families -> their trunk's name; the stripped trunk reads "Stripped <name> Tree"
FAMILIES = {'acacia': 'Acacia', 'birch': 'Birch', 'cherry': 'Cherry', 'crimson': 'Crimson', 'dark_oak': 'Dark Oak',
            'jungle': 'Jungle', 'mangrove': 'Mangrove', 'oak': 'Oak', 'spruce': 'Spruce', 'warped': 'Warped'}
# soil_properties -> rooty block dynamictrees:rooty_<soil> (water is named by stock: "Water Roots")
SOILS = {'brown_terracotta': 'Brown Terracotta', 'clay': 'Clay', 'coarse_dirt': 'Coarse Dirt',
         'crimson_nylium': 'Crimson Nylium', 'deepslate': 'Deepslate', 'dirt': 'Dirt', 'end_stone': 'End Stone',
         'farmland': 'Farmland', 'grass_block': 'Grass Block', 'gravel': 'Gravel',
         'light_gray_terracotta': 'Light Gray Terracotta', 'mangrove_aerial_roots': 'Mangrove Roots', 'moss': 'Moss',
         'moss_block': 'Moss Block', 'mud': 'Mud', 'mycelium': 'Mycelium', 'netherrack': 'Netherrack',
         'orange_terracotta': 'Orange Terracotta', 'podzol': 'Podzol', 'powder_snow': 'Powder Snow',
         'red_sand': 'Red Sand', 'red_terracotta': 'Red Terracotta', 'rooted_dirt': 'Rooted Dirt', 'sand': 'Sand',
         'snow_block': 'Snow Block', 'soul_sand': 'Soul Sand', 'soul_soil': 'Soul Soil', 'stone': 'Stone',
         'terracotta': 'Terracotta', 'warped_nylium': 'Warped Nylium', 'white_terracotta': 'White Terracotta',
         'yellow_terracotta': 'Yellow Terracotta'}


def names():
    """lang key -> English name for every stock block above."""
    out = {'block.dynamictrees.%s_leaves' % k: '%s Leaves' % v for k, v in LEAVES.items()}
    out.update({'block.dynamictrees.stripped_%s_branch' % k: 'Stripped %s Tree' % v for k, v in FAMILIES.items()})
    out.update({'block.dynamictrees.rooty_%s' % k: 'Rooty %s' % v for k, v in SOILS.items()})
    return out
