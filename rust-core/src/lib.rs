use jni::objects::{JClass, JString};
use jni::sys::jint;
use jni::JNIEnv;

const BOARD_CELLS: usize = 64;

fn evaluate(board: &str, perspective: i32) -> i32 {
    if board.len() != BOARD_CELLS || !(perspective == 1 || perspective == -1) {
        return 0;
    }
    let mut score = 0_i32;
    for (index, piece) in board.bytes().enumerate() {
        let row = (index / 8) as i32;
        let col = (index % 8) as i32;
        let (side, mut value) = match piece {
            b'w' => (1, 100),
            b'b' => (-1, 100),
            b'W' => (1, 320),
            b'B' => (-1, 320),
            b'.' => continue,
            _ => return 0,
        };
        if piece == b'w' { value += (6 - row) * 3; }
        if piece == b'b' { value += (row - 1) * 3; }
        if (2..=5).contains(&row) && (2..=5).contains(&col) { value += 4; }
        score += side * value;
    }
    score * perspective
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeEvaluate(
    mut env: JNIEnv,
    _class: JClass,
    board: JString,
    perspective: jint,
) -> jint {
    let text: String = match env.get_string(&board) {
        Ok(value) => value.into(),
        Err(_) => return 0,
    };
    evaluate(&text, perspective)
}

#[cfg(test)]
mod tests {
    use super::evaluate;

    #[test]
    fn evaluates_material_from_both_sides() {
        let board = "w...............................................................";
        assert_eq!(evaluate(board, 1), 118);
        assert_eq!(evaluate(board, -1), -118);
    }

    #[test]
    fn rejects_invalid_board() {
        assert_eq!(evaluate("invalid", 1), 0);
    }
}
