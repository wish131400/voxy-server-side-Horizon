use super::*;

#[test]
fn sky_plan_preserves_overhangs_and_shared_cells() {
    check(include_str!("../../tests/fixtures/worldgen/overworld.json"));
    check(include_str!(
        "../../tests/fixtures/worldgen263/overworld.json"
    ));
}

fn check(data: &str) {
    let doc: Value = serde_json::from_str(data).unwrap();
    let t = Terrain::from_document(303030, &doc).unwrap();
    let plan = t.sky.expect("stock overworld should use the air scan");
    let mut reference = Terrain::from_document(303030, &doc).unwrap();
    reference.sky = None;
    let mut job = t.job(0, 0, false).unwrap();
    let mut skipped = false;
    for (cx, cz) in [
        (41344, 35392),
        (-16, -16),
        (0, 0),
        (44992, 34992),
        (-29499984, 29499984),
    ] {
        job.reset_display_chunk(cx, cz).unwrap();
        job.display = true;
        job.scratch.set_exact_dependencies(false);
        let mut exact = reference.job(cx, cz, false).unwrap();
        let top = t.min_y + t.height;
        skipped |= plan.ceiling(&t.graph, &mut job.scratch, [cx, cz], t.min_y, top, true) < top;
        // Visit lattice points first, then zero-weight edges and interior
        // columns in a different order. No single-column proof may leak.
        for shared in [false, true] {
            job.reuse_density_cells = shared;
            for i in 0..256 {
                let k = if shared { (157 * i) & 255 } else { i };
                let (x, z) = (cx + (k & 15), cz + (k >> 4));
                assert_eq!(
                    job.density_surface(x, z),
                    exact.density_surface(x, z),
                    "{x} {z} shared={shared}"
                );
            }
        }
        // A fresh job has no local corner history. Check the shared proof
        // against the descending reference at lattice edges and interiors.
        let mut fresh = t.job(cx, cz, false).unwrap();
        fresh.display = true;
        fresh.scratch.set_exact_dependencies(false);
        for (dx, dz) in [(15, 15), (4, 8), (0, 0), (0, 15), (15, 0), (7, 3)] {
            let (x, z) = (cx + dx, cz + dz);
            assert_eq!(fresh.density_surface(x, z), exact.density_surface(x, z));
        }
        if t.graph.is_modern() {
            let mut a = t.graph.scratch(cx, cz, 4, 8).unwrap();
            let mut b = reference.graph.scratch(cx, cz, 4, 8).unwrap();
            for i in 0..32 {
                let (x, z) = (cx + (i & 15), cz + ((i * 7 + i / 16) & 15));
                assert_eq!(
                    t.preview_height(x, z, &mut a),
                    reference.preview_height(x, z, &mut b),
                    "{x} {z}"
                );
            }
        }
    }
    assert!(skipped);
}

#[test]
fn sky_plan_declines_unrecognized_density() {
    let mut doc: Value =
        serde_json::from_str(include_str!("../../tests/fixtures/worldgen/overworld.json")).unwrap();
    doc["settings"]["noise_router"]["final_density"] = serde_json::json!(1.);
    let t = Terrain::from_document(123, &doc).unwrap();
    assert!(t.sky.is_none());
    let mut j = t.job(-16, 0, false).unwrap();
    j.display = true;
    assert_eq!(j.density_surface(-1, 0), Some(t.min_y + t.height - 1));
}

#[test]
fn classic_air_scan_matches_ordered_initial_and_high_terrain() {
    for vertical in [1, 2] {
        let mut doc: Value = serde_json::from_str(include_str!(
            "../../tests/fixtures/worldgen/overworld.json"
        )).unwrap();
        doc["settings"]["noise"]["size_vertical"] = serde_json::json!(vertical);
        let router = &mut doc["settings"]["noise_router"];
        let gradient = serde_json::json!({
            "type":"minecraft:y_clamped_gradient", "from_y":-64,
            "to_y":320, "from_value":-64.0, "to_value":320.0
        });
        if vertical == 2 {
            router["initial_density_without_jaggedness"] = serde_json::json!({
                "type":"minecraft:cache_2d", "argument":gradient
            });
        }
        let mut branch = &mut router["final_density"]["argument1"]["argument"]["argument2"]
            ["argument"]["argument"];
        for _ in 0..6 {
            branch = &mut branch["argument2"];
        }
        assert_eq!(branch["type"], "minecraft:range_choice");
        if vertical == 1 {
            branch["when_in_range"]["argument1"] = serde_json::json!({
                "type":"minecraft:max", "argument1":"minecraft:overworld/sloped_cheese",
                "argument2":{
                    "type":"minecraft:range_choice", "input":gradient,
                    "min_inclusive":188.0, "max_exclusive":189.0,
                    "when_in_range":1.0, "when_out_of_range":-64.0
                }
            });
            branch["when_in_range"]["argument2"] = serde_json::json!(2.0);
        } else {
            branch["input"] = serde_json::json!("minecraft:overworld/depth");
            branch["when_in_range"]["argument1"] = branch["input"].clone();
        }
        let t = Terrain::from_document(303030, &doc).unwrap();
        assert!(t.sky.is_some(), "vertical={vertical}");
        let mut reference = Terrain::from_document(303030, &doc).unwrap();
        reference.sky = None;
        for (cx, cz) in [(-16, -16), (41344, 35392)] {
            let mut exact = reference.job(cx, cz, false).unwrap();
            for shared in [false, true] {
                let mut job = t.job(cx, cz, false).unwrap();
                job.display = true;
                job.reuse_density_cells = shared;
                for (dx, dz) in [(0, 0), (4, 8), (15, 15), (0, 15), (7, 3)] {
                    let (x, z) = (cx + dx, cz + dz);
                    let expected = exact.density_surface(x, z);
                    if vertical == 1 {
                        assert!(expected.unwrap() >= 188);
                    }
                    assert_eq!(job.density_surface(x, z), expected,
                        "vertical={vertical} shared={shared} at {x} {z}");
                }
            }
        }
    }
}

#[test]
fn guided_preview_handles_both_router_formats_and_rejects_non_exterior_graphs() {
    for data in [include_str!("../../tests/fixtures/worldgen/overworld.json"),
                 include_str!("../../tests/fixtures/worldgen263/overworld.json")] {
        let doc: Value = serde_json::from_str(data).unwrap();
        let t = Terrain::from_document(42, &doc).unwrap();
        let root = t.preview_estimator().expect("vanilla overworld should use guided preview");
        for (x,z) in [(-16,16), (0,0), (9216,-1248), (-29499984,29499984)] {
            let mut s = t.graph.scratch(x, z, t.cell_width, t.cell_height).unwrap();
            let y = t.guided_preview_height(root, x, z, &mut s);
            assert!(y > t.min_y && y < t.min_y + t.height);
            let mut check = t.graph.scratch(x, z, t.cell_width, t.cell_height).unwrap();
            assert!(t.graph.compute(t.final_density, [x,y-1,z], Mode::Raw, &mut check) > 0.);
            assert!(t.graph.compute(t.final_density, [x,y,z], Mode::Raw, &mut check) <= 0.);
        }
    }
    for data in [include_str!("../../tests/fixtures/worldgen/nether.json"),
                 include_str!("../../tests/fixtures/worldgen/end.json")] {
        let doc: Value = serde_json::from_str(data).unwrap();
        assert!(Terrain::from_document(42, &doc).unwrap().preview_estimator().is_none());
    }
}

#[test]
fn preview_accepts_positive_scale_inside_interpolation_without_changing_sky_proofs() {
    let mut doc: Value = serde_json::from_str(include_str!("../../tests/fixtures/worldgen/overworld.json")).unwrap();
    let root = &mut doc["settings"]["noise_router"]["final_density"]["argument1"]["argument"];
    let input = root["argument2"]["argument"].take();
    assert!(input.is_object());
    *root = serde_json::json!({"type":"minecraft:interpolated", "argument":{
        "type":"minecraft:mul", "argument1":0.64, "argument2":input
    }});
    let t = Terrain::from_document(42, &doc).unwrap();
    assert!(t.sky.is_none());
    assert!(t.preview_estimator().is_some());
    doc["settings"]["noise_router"]["final_density"]["argument1"]["argument"]["argument"]["argument1"] = serde_json::json!(-0.64);
    assert!(Terrain::from_document(42, &doc).unwrap().preview_estimator().is_none());
}
